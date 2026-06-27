package com.lingying.digitalhuman.schedule.jobhandler;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.lingying.digitalhuman.common.constant.VideoProjectCreateType;
import com.lingying.digitalhuman.common.trace.BizRootType;
import com.lingying.digitalhuman.common.trace.BizStep;
import com.lingying.digitalhuman.common.trace.BizTraceContext;
import com.lingying.digitalhuman.common.constants.LockKeyConstants;
import com.lingying.digitalhuman.core.entity.VideoProject;
import com.lingying.digitalhuman.core.json.FailReasonCodec;
import com.lingying.digitalhuman.core.json.FailReasonDomain;
import com.lingying.digitalhuman.core.json.FailReasonPayload;
import com.lingying.digitalhuman.core.json.FailReasonTranslator;
import com.lingying.digitalhuman.core.salescreative.SalesCreativePipelineCodec;
import com.lingying.digitalhuman.core.salescreative.SalesCreativePipelineContext;
import com.lingying.digitalhuman.integration.digitalhuman.config.DigitalHumanRoutingProperties;
import com.lingying.digitalhuman.integration.digitalhuman.dto.IntegrationResult;
import com.lingying.digitalhuman.integration.digitalhuman.dto.TaskStatusResult;
import com.lingying.digitalhuman.integration.digitalhuman.dto.VideoInfoResult;
import com.lingying.digitalhuman.integration.digitalhuman.facade.DigitalHumanIntegrationFacade;
import com.lingying.digitalhuman.schedule.consumer.video.SalesCreativeOrchestrator;
import com.lingying.digitalhuman.schedule.consumer.video.VideoProjectDuixCompensateSupport;
import com.lingying.digitalhuman.schedule.consumer.video.VideoProjectDuixWaitTracker;
import com.lingying.digitalhuman.schedule.consumer.video.VideoProjectStuckNotifySupport;
import com.lingying.digitalhuman.schedule.consumer.video.VideoProjectStuckResumeHelper;
import com.lingying.digitalhuman.schedule.service.IVideoProjectService;
import com.lingying.digitalhuman.schedule.util.ScheduleLogUtils;
import com.lingying.digitalhuman.taskqueue.TaskQueueService;
import com.lingying.digitalhuman.taskqueue.TaskQueueTypeResolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * 长时间未完结的视频作品补偿：
 * <ul>
 *   <li>有 thirdpartyTaskId：主动查询第三方状态，写库并 SSE 通知</li>
 *   <li>无 thirdpartyTaskId：按路由自动投递 MQ resume</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VideoProjectStuckCompensationJob {

    private final IVideoProjectService videoProjectService;
    private final DigitalHumanIntegrationFacade digitalHumanIntegration;
    private final DigitalHumanRoutingProperties digitalHumanRoutingProperties;
    private final RedissonClient redissonClient;
    private final VideoProjectStuckNotifySupport notifySupport;
    private final VideoProjectStuckResumeHelper resumeHelper;
    private final SalesCreativeOrchestrator salesCreativeOrchestrator;
    private final VideoProjectDuixWaitTracker duixWaitTracker;
    private final TaskQueueService taskQueueService;

    @Scheduled(fixedDelay = 120_000, initialDelay = 60_000)
    public void compensateStuckProjects() {
        int stuckMinutes = digitalHumanRoutingProperties.getVideoProjectStuckMinutes();
        LocalDateTime threshold = LocalDateTime.now().minusMinutes(stuckMinutes);
        log.info(">>>> 视频作品补偿扫描开始，stuckMinutes={}, 阈值时间={}", stuckMinutes, threshold);
        compensateDuixVideoWaiting();
        compensateWithTaskId(threshold);
        compensateWithoutTaskId(threshold);
        compensateSalesCreativeReadyToCompose(LocalDateTime.now().minusMinutes(3));
        log.debug(">>>> 视频作品补偿扫描结束");
    }

    private void compensateWithTaskId(LocalDateTime threshold) {
        List<VideoProject> stuckList = videoProjectService.list(new LambdaQueryWrapper<VideoProject>()
                .in(VideoProject::getStatus, Arrays.asList(0, 3))
                .isNotNull(VideoProject::getThirdpartyTaskId)
                .ne(VideoProject::getThirdpartyTaskId, "")
                .lt(VideoProject::getUpdatedAt, threshold)
                .last("LIMIT 50"));
        if (stuckList.isEmpty()) {
            return;
        }
        log.info(">>>> 视频作品补偿（有 taskId）：发现 {} 条超时未完结记录", stuckList.size());
        for (VideoProject project : stuckList) {
            compensateOneWithTaskId(project);
        }
    }

    private void compensateWithoutTaskId(LocalDateTime threshold) {
        List<VideoProject> stuckList = videoProjectService.list(new LambdaQueryWrapper<VideoProject>()
                .in(VideoProject::getStatus, Arrays.asList(0, 3))
                .and(w -> w.isNull(VideoProject::getThirdpartyTaskId)
                        .or()
                        .eq(VideoProject::getThirdpartyTaskId, ""))
                .lt(VideoProject::getUpdatedAt, threshold)
                .last("LIMIT 50"));
        if (stuckList.isEmpty()) {
            return;
        }
        log.info(">>>> 视频作品补偿（无 taskId）：发现 {} 条超时未提交第三方记录", stuckList.size());
        for (VideoProject project : stuckList) {
            compensateOneWithoutTaskId(project);
        }
    }

    private void compensateOneWithTaskId(VideoProject project) {
        String lockKey = LockKeyConstants.VIDEO_PROJECT_COMPENSATE.formatted(project.getId());
        RLock lock = redissonClient.getLock(lockKey);
        boolean acquired = false;
        try {
            acquired = lock.tryLock(0, 5, TimeUnit.MINUTES);
            if (!acquired) {
                log.debug(">>>> 视频作品 {} 有 taskId 补偿：获取锁失败，跳过本轮", project.getId());
                return;
            }
            VideoProject fresh = videoProjectService.getById(project.getId());
            applyVideoProjectCompensateTrace(fresh);
            if (fresh == null || fresh.getStatus() == null
                    || (!Objects.equals(fresh.getStatus(), 0) && !Objects.equals(fresh.getStatus(), 3))) {
                log.debug(">>>> 视频作品 {} 有 taskId 补偿：状态已变 status={}，跳过", project.getId(),
                        fresh != null ? fresh.getStatus() : "null");
                return;
            }
            if (StrUtil.isBlank(fresh.getThirdpartyTaskId())) {
                log.debug(">>>> 视频作品 {} 有 taskId 补偿：重新查询后 thirdpartyTaskId 为空，跳过", project.getId());
                return;
            }
            // 编排器 onMainVideoReady / tryCompose 与补偿共用 VIDEO_PROJECT_COMPENSATE 锁，须先释放再调用
            releaseLockIfHeld(lock, acquired);
            acquired = false;
            compensatePollThirdParty(fresh);
        } catch (Exception e) {
            log.error(">>>> 视频作品 {} 补偿查询失败", project.getId(), e);
        } finally {
            BizTraceContext.clear();
            if (acquired && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private void compensateOneWithoutTaskId(VideoProject project) {
        String lockKey = LockKeyConstants.VIDEO_PROJECT_COMPENSATE.formatted(project.getId());
        RLock lock = redissonClient.getLock(lockKey);
        boolean acquired = false;
        try {
            acquired = lock.tryLock(0, 5, TimeUnit.MINUTES);
            if (!acquired) {
                log.debug(">>>> 视频作品 {} 无 taskId 补偿：获取锁失败，跳过本轮", project.getId());
                return;
            }
            VideoProject fresh = videoProjectService.getById(project.getId());
            applyVideoProjectCompensateTrace(fresh);
            if (fresh == null || fresh.getStatus() == null
                    || (!Objects.equals(fresh.getStatus(), 0) && !Objects.equals(fresh.getStatus(), 3))) {
                if (fresh != null) {
                    log.debug(">>>> 视频作品 {} 无 taskId 补偿：重新查询后状态已变 status={}，跳过", project.getId(), fresh.getStatus());
                }
                return;
            }
            if (StrUtil.isNotBlank(fresh.getThirdpartyTaskId())) {
                log.debug(">>>> 视频作品 {} 无 taskId 补偿：重新查询后已有 thirdpartyTaskId={}，转有 taskId 逻辑", project.getId(), fresh.getThirdpartyTaskId());
                return;
            }
            // 对于销售创作项目，检查数字人锁是否被持有（表示口播分支正在运行，无需补偿）
            if (Objects.equals(fresh.getCreateType(), VideoProjectCreateType.SALES_CREATIVE)
                    && fresh.getDigitalHumanId() != null) {
                String dhLockKey = LockKeyConstants.DH_GEN_COMPENSATE.formatted(fresh.getDigitalHumanId());
                RLock dhLock = redissonClient.getLock(dhLockKey);
                if (dhLock.isLocked()) {
                    log.info(">>>> 销售创作项目 {} 数字人锁被持有(dhId={})，口播分支正在运行，跳过本轮补偿",
                            project.getId(), fresh.getDigitalHumanId());
                    return;
                }
            }
            log.info(">>>> 视频作品 {} 无 taskId 补偿：状态校验通过，准备投递 resume MQ (createType={})", project.getId(), fresh.getCreateType());
            // 状态校验通过，提前释放锁再投递 MQ，避免 Consumer 锁竞争
            lock.unlock();
            acquired = false;
            boolean result = resumeHelper.tryResumeWithoutTaskId(fresh);
            log.info(">>>> 视频作品 {} 无 taskId 补偿：resume 结果={}", project.getId(), result);
        } catch (Exception e) {
            log.error(">>>> 视频作品 {} 无 taskId 补偿 resume 失败", project.getId(), e);
        } finally {
            BizTraceContext.clear();
            if (acquired && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private static void applyVideoProjectCompensateTrace(VideoProject project) {
        if (project == null || project.getId() == null) {
            return;
        }
        BizRootType rootType = BizRootType.VIDEO_PROJECT;
        if (Objects.equals(project.getCreateType(), VideoProjectCreateType.SALES_CREATIVE)) {
            rootType = BizRootType.SALES_CREATIVE;
        } else if (Objects.equals(project.getCreateType(), VideoProjectCreateType.FAST)) {
            rootType = BizRootType.FAST_VIDEO_V2;
        }
        BizTraceContext.set(rootType, project.getId(), BizStep.COMPENSATE, project.getTrainingVideoId());
    }

    private void compensatePollThirdParty(VideoProject project) throws Exception {
        if (Objects.equals(project.getCreateType(), VideoProjectCreateType.SALES_CREATIVE)) {
            log.info(">>>> 销售创作项目 {} 进入 Duix 补偿轮询 taskCode={} duixWaitActive={}",
                    project.getId(), project.getThirdpartyTaskId(),
                    duixWaitTracker.isWaiting(project.getId()));
            compensateSalesCreativePollThirdParty(project);
            return;
        }

        compensateStandardVideoPollThirdParty(project);
    }

    /**
     * 常规/快速创作：Duix 轮询补偿，写终态并通知前端。
     */
    private void compensateStandardVideoPollThirdParty(VideoProject project) throws Exception {
        String taskCode = project.getThirdpartyTaskId();
        String dhProvider = project.getDhProviderCode();
        String sseId = resumeHelper.resolveSseId(project);
        boolean duixWaitActive = duixWaitTracker.isWaiting(project.getId());
        boolean hardExpired = duixWaitActive && duixWaitTracker.isHardExpired(project.getId());
        long waitAgeMin = duixWaitActive ? duixWaitTracker.resolveWaitAgeMinutes(project.getId()) : -1L;

        log.info(">>>> 视频作品 {} Duix 补偿查询开始 createType={} provider={} taskCode={} duixWaitActive={} waitAgeMin={} hardExpired={}",
                project.getId(), project.getCreateType(), dhProvider, taskCode, duixWaitActive, waitAgeMin, hardExpired);

        IntegrationResult<TaskStatusResult> statusResp =
                pollDuixTaskStatus(project.getId(), project.getCreateType(), dhProvider, taskCode);
        if (statusResp == null || statusResp.getData() == null) {
            log.warn(">>>> 视频作品 {} 查询任务状态无有效数据, taskCode={} waitAgeMin={}",
                    project.getId(), taskCode, waitAgeMin);
            if (duixWaitActive) {
                duixWaitTracker.refresh(project.getId());
            }
            return;
        }
        TaskStatusResult taskStatus = statusResp.getData();
        String rawMsg = StrUtil.blankToDefault(taskStatus.getMessage(), statusResp.getMessage());

        if (VideoProjectDuixCompensateSupport.isAmbiguousPoll(statusResp)) {
            log.warn(">>>> 视频作品 {} Duix 补偿结果不可判定，跳过本轮（防误杀）。"
                            + "createType={}, code={}, status={}, taskMsg={}, envelopeMsg={}, waitAgeMin={}",
                    project.getId(), project.getCreateType(), statusResp.getCode(), taskStatus.getStatus(),
                    taskStatus.getMessage(), statusResp.getMessage(), waitAgeMin);
            if (duixWaitActive) {
                duixWaitTracker.refresh(project.getId());
            }
            return;
        }

        if (taskStatus.getStatus() != null && taskStatus.getStatus().isCompleted()) {
            String videoUrl = resolveDuixVideoUrl(project.getId(), project.getCreateType(), dhProvider,
                    taskCode, taskStatus);
            if (StrUtil.isBlank(videoUrl)) {
                duixWaitTracker.clear(project.getId(), "completed_without_video_url");
                markStandardVideoFailed(project, sseId, "第三方任务已完成但未返回视频地址");
                log.warn(">>>> 视频作品 {} 已完成但未解析到 video_url, taskCode={} waitAgeMin={}",
                        project.getId(), taskCode, waitAgeMin);
                return;
            }
            duixWaitTracker.clear(project.getId(), "compensate_poll_completed");
            boolean updated = videoProjectService.update(new LambdaUpdateWrapper<VideoProject>()
                    .eq(VideoProject::getId, project.getId())
                    .in(VideoProject::getStatus, Arrays.asList(0, 3))
                    .set(VideoProject::getStatus, 1)
                    .set(VideoProject::getVideoUrl, videoUrl)
                    .set(StrUtil.isNotBlank(taskStatus.getMessage()), VideoProject::getReason, taskStatus.getMessage()));
            if (updated) {
                notifySupport.publishSuccess(project.getId(), project.getUserId(), sseId, videoUrl);
                taskQueueService.settle(
                        TaskQueueTypeResolver.resolveVideoProjectTaskType(project.getCreateType()),
                        project.getId(), true);
                log.info(">>>> 视频作品 {} 补偿标记为成功 waitAgeMin={} taskCode={}",
                        project.getId(), waitAgeMin, taskCode);
            }
            return;
        }

        if (VideoProjectDuixCompensateSupport.shouldFailDuixPoll(statusResp, duixWaitActive, hardExpired)) {
            duixWaitTracker.clear(project.getId(), hardExpired ? "hard_timeout" : "duix_failed");
            String failMsg = taskStatus.getStatus() != null && taskStatus.getStatus().isFailed()
                    ? StrUtil.blankToDefault(rawMsg, "第三方任务失败")
                    : "第三方视频等待超时，请稍后重试";
            markStandardVideoFailed(project, sseId, failMsg);
            log.warn(">>>> 视频作品 {} 补偿标记为失败 reason={} createType={} waitAgeMin={} hardExpired={} taskCode={}",
                    project.getId(), failMsg, project.getCreateType(), waitAgeMin, hardExpired, taskCode);
            return;
        }

        if (duixWaitActive) {
            duixWaitTracker.refresh(project.getId());
        }
        log.info(">>>> 视频作品 {} Duix 仍在进行, status={}, progress={} waitAgeMin={}",
                project.getId(), taskStatus.getStatus(), taskStatus.getProgress(), waitAgeMin);
    }

    private void markStandardVideoFailed(VideoProject project, String sseId, String systemFailReason) {
        FailReasonPayload failPayload = FailReasonTranslator.translateSystemReason(
                systemFailReason, FailReasonDomain.VIDEO_PROJECT);
        videoProjectService.update(new LambdaUpdateWrapper<VideoProject>()
                .eq(VideoProject::getId, project.getId())
                .in(VideoProject::getStatus, Arrays.asList(0, 3))
                .set(VideoProject::getStatus, 2)
                .set(VideoProject::getReason, FailReasonCodec.toJson(
                        failPayload.getUserReason(),
                        failPayload.getSystemFailReason())));
        notifySupport.publishFailure(project.getId(), project.getUserId(), sseId, failPayload);
        taskQueueService.settle(
                TaskQueueTypeResolver.resolveVideoProjectTaskType(project.getCreateType()),
                project.getId(), false);
    }

    /**
     * 所有视频作品：有 Duix 在途标记时主动轮询（不依赖 updatedAt 超时）。
     */
    private void compensateDuixVideoWaiting() {
        List<VideoProject> waitingList = videoProjectService.list(new LambdaQueryWrapper<VideoProject>()
                .in(VideoProject::getStatus, Arrays.asList(0, 3))
                .isNotNull(VideoProject::getThirdpartyTaskId)
                .ne(VideoProject::getThirdpartyTaskId, "")
                .last("LIMIT 50"));
        if (waitingList.isEmpty()) {
            return;
        }
        int polled = 0;
        int withMarker = 0;
        int noMarkerSkipped = 0;
        int readyCleared = 0;
        for (VideoProject project : waitingList) {
            if (!duixWaitTracker.isWaiting(project.getId())) {
                noMarkerSkipped++;
                continue;
            }
            withMarker++;
            SalesCreativePipelineContext ctx = SalesCreativePipelineCodec.parse(project.getPipelineContext());
            if (ctx.isMainVideoReady()) {
                duixWaitTracker.clear(project.getId(), "main_video_ready");
                readyCleared++;
                continue;
            }
            compensateOneWithTaskId(project);
            polled++;
        }
        log.info(">>>> 视频作品 Duix 在途扫描：候选={} 有标记={} 无标记跳过={} 已就绪清标={} 本轮轮询={}",
                waitingList.size(), withMarker, noMarkerSkipped, readyCleared, polled);
    }

    /**
     * 销售创作：Duix 口播完成后走中间态 + 合成续跑，不能按常规作品直接写终态 success。
     */
    private void compensateSalesCreativePollThirdParty(VideoProject project) throws Exception {
        String busyReason = resolveSalesCreativeExecutionBusyReason(project);
        if (busyReason != null) {
            log.info(">>>> 销售创作项目 {} Duix 补偿跳过：本地分支仍在执行 reason={}",
                    project.getId(), busyReason);
            return;
        }

        String taskCode = project.getThirdpartyTaskId();
        String dhProvider = project.getDhProviderCode();
        String sseId = resumeHelper.resolveSseId(project);
        boolean duixWaitActive = duixWaitTracker.isWaiting(project.getId());
        boolean hardExpired = duixWaitActive && duixWaitTracker.isHardExpired(project.getId());
        long waitAgeMin = duixWaitActive ? duixWaitTracker.resolveWaitAgeMinutes(project.getId()) : -1L;

        log.info(">>>> 销售创作项目 {} Duix 补偿查询开始 provider={} taskCode={} duixWaitActive={} waitAgeMin={} hardExpired={}",
                project.getId(), dhProvider, taskCode, duixWaitActive, waitAgeMin, hardExpired);

        IntegrationResult<TaskStatusResult> statusResp =
                pollDuixTaskStatus(project.getId(), project.getCreateType(), dhProvider, taskCode);
        if (statusResp == null || statusResp.getData() == null) {
            log.warn(">>>> 销售创作项目 {} 查询任务状态无有效数据, taskCode={} waitAgeMin={}",
                    project.getId(), taskCode, waitAgeMin);
            if (duixWaitActive) {
                duixWaitTracker.refresh(project.getId());
            }
            return;
        }
        TaskStatusResult taskStatus = statusResp.getData();
        String rawMsg = StrUtil.blankToDefault(taskStatus.getMessage(), statusResp.getMessage());

        if (isDuixTaskNotFound(rawMsg)) {
            handleSalesCreativeDuixTaskNotFound(project, sseId);
            return;
        }

        if (VideoProjectDuixCompensateSupport.isAmbiguousPoll(statusResp)) {
            log.warn(">>>> 销售创作项目 {} Duix 补偿结果不可判定，跳过本轮（防误杀）。"
                            + "code={}, status={}, taskMsg={}, envelopeMsg={}, waitAgeMin={}",
                    project.getId(), statusResp.getCode(), taskStatus.getStatus(),
                    taskStatus.getMessage(), statusResp.getMessage(), waitAgeMin);
            if (duixWaitActive) {
                duixWaitTracker.refresh(project.getId());
            }
            return;
        }

        if (taskStatus.getStatus() != null && taskStatus.getStatus().isCompleted()) {
            String videoUrl = resolveDuixVideoUrl(project.getId(), project.getCreateType(), dhProvider,
                    taskCode, taskStatus);
            if (StrUtil.isBlank(videoUrl)) {
                duixWaitTracker.clear(project.getId(), "completed_without_video_url");
                salesCreativeOrchestrator.failProject(project.getId(), sseId, "第三方口播已完成但未返回视频地址");
                log.warn(">>>> 销售创作项目 {} 口播已完成但未解析到 video_url, taskCode={} waitAgeMin={}",
                        project.getId(), taskCode, waitAgeMin);
                return;
            }
            duixWaitTracker.clear(project.getId(), "compensate_poll_completed");
            salesCreativeOrchestrator.onMainVideoReady(project.getId(), videoUrl);
            log.info(">>>> 销售创作项目 {} 补偿检测到口播完成，已触发合成续跑 waitAgeMin={} taskCode={}",
                    project.getId(), waitAgeMin, taskCode);
            return;
        }

        if (VideoProjectDuixCompensateSupport.shouldFailDuixPoll(statusResp, duixWaitActive, hardExpired)) {
            duixWaitTracker.clear(project.getId(), hardExpired ? "hard_timeout" : "duix_failed");
            String failMsg = taskStatus.getStatus() != null && taskStatus.getStatus().isFailed()
                    ? StrUtil.blankToDefault(rawMsg, "第三方口播任务失败")
                    : "第三方口播等待超时，请稍后重试";
            salesCreativeOrchestrator.failProject(project.getId(), sseId, failMsg);
            log.warn(">>>> 销售创作项目 {} 补偿标记为失败 reason={} status={} waitAgeMin={} hardExpired={} taskCode={}",
                    project.getId(), failMsg, taskStatus.getStatus(), waitAgeMin, hardExpired, taskCode);
            return;
        }

        if (duixWaitActive) {
            duixWaitTracker.refresh(project.getId());
        }
        log.info(">>>> 销售创作项目 {} Duix 口播仍在进行, status={}, progress={} waitAgeMin={}",
                project.getId(), taskStatus.getStatus(), taskStatus.getProgress(), waitAgeMin);
    }

    private void handleSalesCreativeDuixTaskNotFound(VideoProject project, String sseId) {
        Long dhId = project.getDigitalHumanId();
        if (dhId != null) {
            String dhLockKey = LockKeyConstants.DH_GEN_COMPENSATE.formatted(dhId);
            RLock dhLock = redissonClient.getLock(dhLockKey);
            if (dhLock.isLocked()) {
                log.warn(">>>> 销售创作项目 {} Duix 返回任务不存在，但主分支正在运行(dhId={})，跳过本轮",
                        project.getId(), dhId);
                return;
            }
        }
        log.warn(">>>> 销售创作项目 {} Duix 返回任务不存在(dhId={})，清除 taskId 并发起续跑",
                project.getId(), project.getDigitalHumanId());
        duixWaitTracker.clear(project.getId(), "duix_task_not_found");
        boolean cleared = videoProjectService.update(new LambdaUpdateWrapper<VideoProject>()
                .eq(VideoProject::getId, project.getId())
                .in(VideoProject::getStatus, Arrays.asList(0, 3))
                .set(VideoProject::getThirdpartyTaskId, null));
        if (cleared) {
            salesCreativeOrchestrator.resume(project.getId());
        } else {
            log.warn(">>>> 销售创作项目 {} 清除 taskId 失败（状态可能已变），跳过", project.getId());
        }
    }

    private String resolveSalesCreativeExecutionBusyReason(VideoProject project) {
        if (project == null || project.getId() == null) {
            return null;
        }
        Long projectId = project.getId();
        if (redissonClient.getLock(LockKeyConstants.VIDEO_PROJECT_COMPENSATE.formatted(projectId)).isLocked()) {
            return "video_project_compensate_lock";
        }
        if (project.getDigitalHumanId() != null
                && redissonClient.getLock(LockKeyConstants.DH_GEN_COMPENSATE.formatted(project.getDigitalHumanId()))
                .isLocked()) {
            return "dh_gen_compensate_lock";
        }
        if (salesCreativeOrchestrator.isBrollGenerationInFlight(projectId)) {
            return "broll_in_flight";
        }
        return null;
    }

    /**
     * Duix 异步任务刚提交时短暂不可见，或主分支完成后任务被丢弃。
     * 补偿检测到后根据主分支状态决定：主分支运行中则跳过，已停止则清除 taskId 并发起续跑重新提交。
     */
    private static void releaseLockIfHeld(RLock lock, boolean acquired) {
        if (acquired && lock != null && lock.isHeldByCurrentThread()) {
            lock.unlock();
        }
    }

    private static boolean isDuixTaskNotFound(String msg) {
        if (StrUtil.isBlank(msg)) {
            return false;
        }
        String lower = msg.toLowerCase(Locale.ROOT);
        return lower.contains("task not found") || lower.contains("任务不存在");
    }

    /**
     * 销售创作：口播与空镜均已就绪但未合成终态时，主动触发 resume。
     */
    private void compensateSalesCreativeReadyToCompose(LocalDateTime threshold) {
        List<VideoProject> stuckList = videoProjectService.list(new LambdaQueryWrapper<VideoProject>()
                .eq(VideoProject::getCreateType, VideoProjectCreateType.SALES_CREATIVE)
                .in(VideoProject::getStatus, Arrays.asList(0, 3))
                .lt(VideoProject::getUpdatedAt, threshold)
                .last("LIMIT 50"));
        if (stuckList.isEmpty()) {
            return;
        }
        log.info(">>>> 销售创作合成续跑补偿：发现 {} 条待合成记录（阈值 3 分钟）", stuckList.size());
        for (VideoProject project : stuckList) {
            compensateOneSalesCreativeReadyToCompose(project);
        }
    }

    private void compensateOneSalesCreativeReadyToCompose(VideoProject project) {
        String lockKey = LockKeyConstants.VIDEO_PROJECT_COMPENSATE.formatted(project.getId());
        RLock lock = redissonClient.getLock(lockKey);
        boolean acquired = false;
        try {
            acquired = lock.tryLock(0, 5, TimeUnit.MINUTES);
            if (!acquired) {
                log.debug(">>>> 销售创作项目 {} 补偿合成续跑：获取锁失败，跳过", project.getId());
                return;
            }
            VideoProject fresh = videoProjectService.getById(project.getId());
            applyVideoProjectCompensateTrace(fresh);
            if (fresh == null || fresh.getStatus() == null
                    || (!Objects.equals(fresh.getStatus(), 0) && !Objects.equals(fresh.getStatus(), 3))) {
                log.debug(">>>> 销售创作项目 {} 补偿合成续跑：重新查询后状态已变 status={}，跳过", project.getId(),
                        fresh != null ? fresh.getStatus() : "null");
                return;
            }
            SalesCreativePipelineContext ctx = SalesCreativePipelineCodec.parse(fresh.getPipelineContext());
            if (!ctx.isBrollReady() || !ctx.isMainVideoReady()) {
                log.debug(">>>> 销售创作项目 {} 补偿合成续跑：前置条件未满足 brollReady={} mainVideoReady={}，跳过",
                        project.getId(), ctx.isBrollReady(), ctx.isMainVideoReady());
                return;
            }
            if (SalesCreativePipelineContext.STAGE_DONE.equals(ctx.getStage())
                    || SalesCreativePipelineContext.STAGE_COMPOSING.equals(ctx.getStage())) {
                log.debug(">>>> 销售创作项目 {} 补偿合成续跑：阶段已完结 stage={}，跳过", project.getId(), ctx.getStage());
                return;
            }
            if (salesCreativeOrchestrator.isBrollGenerationInFlight(fresh.getId())) {
                log.debug(">>>> 销售创作项目 {} 补偿合成续跑：空镜仍在生成，跳过本轮", fresh.getId());
                return;
            }
            log.info(">>>> 销售创作项目 {} 补偿触发合成续跑 brollReady={} mainVideoReady={} stage={}",
                    fresh.getId(), ctx.isBrollReady(), ctx.isMainVideoReady(), ctx.getStage());
            // tryCompose 与补偿共用 VIDEO_PROJECT_COMPENSATE 锁，须先释放再调用编排器
            releaseLockIfHeld(lock, acquired);
            acquired = false;
            salesCreativeOrchestrator.resumeComposeOnly(fresh.getId());
        } catch (Exception e) {
            log.error(">>>> 销售创作项目 {} 补偿合成续跑失败", project.getId(), e);
        } finally {
            BizTraceContext.clear();
            if (acquired && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private String resolveDuixVideoUrl(Long projectId, Integer createType, String provider,
                                       String taskCode, TaskStatusResult taskStatus) throws Exception {
        if (taskStatus != null && StrUtil.isNotBlank(taskStatus.getVideoUrl())) {
            return taskStatus.getVideoUrl().trim();
        }
        String videoId = taskStatus != null && StrUtil.isNotBlank(taskStatus.getVideoId())
                ? taskStatus.getVideoId().trim() : taskCode;
        IntegrationResult<VideoInfoResult> videoInfoResp =
                pollDuixVideoInfo(projectId, createType, provider, videoId);
        return videoInfoResp != null && videoInfoResp.getData() != null
                ? videoInfoResp.getData().getVideoUrl() : null;
    }

    private IntegrationResult<TaskStatusResult> pollDuixTaskStatus(Long projectId, Integer createType,
                                                                 String provider, String taskCode) throws Exception {
        log.info(">>>> Duix 轮询 getTaskStatus 请求 projectId={} createType={} provider={} taskCode={}",
                projectId, createType, provider, taskCode);
        IntegrationResult<TaskStatusResult> statusResp = digitalHumanIntegration.getTaskStatus(provider, taskCode);
        log.info(">>>> Duix 轮询 getTaskStatus 结果 projectId={} {}",
                projectId, formatTaskStatusForLog(statusResp));
        return statusResp;
    }

    private IntegrationResult<VideoInfoResult> pollDuixVideoInfo(Long projectId, Integer createType,
                                                                 String provider, String videoId) throws Exception {
        log.info(">>>> Duix 轮询 getVideoInfo 请求 projectId={} createType={} provider={} videoId={}",
                projectId, createType, provider, videoId);
        IntegrationResult<VideoInfoResult> videoInfoResp = digitalHumanIntegration.getVideoInfo(provider, videoId);
        log.info(">>>> Duix 轮询 getVideoInfo 结果 projectId={} {}",
                projectId, formatVideoInfoForLog(videoInfoResp));
        return videoInfoResp;
    }

    private static String formatTaskStatusForLog(IntegrationResult<TaskStatusResult> result) {
        if (result == null) {
            return "result=null";
        }
        TaskStatusResult data = result.getData();
        if (data == null) {
            return String.format("code=%d, envelopeMsg=%s, data=null",
                    result.getCode(), result.getMessage());
        }
        return String.format("code=%d, envelopeMsg=%s, status=%s, progress=%s, taskMsg=%s, videoUrl=%s, ambiguous=%s",
                result.getCode(), result.getMessage(), data.getStatus(), data.getProgress(), data.getMessage(),
                StrUtil.isNotBlank(data.getVideoUrl()) ? "present" : "null",
                VideoProjectDuixCompensateSupport.isAmbiguousPoll(result));
    }

    private static String formatVideoInfoForLog(IntegrationResult<VideoInfoResult> result) {
        if (result == null) {
            return "result=null";
        }
        VideoInfoResult data = result.getData();
        if (data == null) {
            return String.format("code=%d, envelopeMsg=%s, data=null",
                    result.getCode(), result.getMessage());
        }
        return String.format("code=%d, envelopeMsg=%s, videoUrl=%s, duration=%s, resolution=%s",
                result.getCode(), result.getMessage(),
                ScheduleLogUtils.maskUrl(data.getVideoUrl(), 200),
                data.getDuration(), data.getResolution());
    }
}
