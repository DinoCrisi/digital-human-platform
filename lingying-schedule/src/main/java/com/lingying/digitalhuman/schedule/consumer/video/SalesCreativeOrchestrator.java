package com.lingying.digitalhuman.schedule.consumer.video;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.lingying.digitalhuman.common.constant.VideoProjectCreateType;
import com.lingying.digitalhuman.common.trace.BizStep;
import com.lingying.digitalhuman.common.trace.BizTraceContext;
import com.lingying.digitalhuman.common.constants.LockKeyConstants;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.common.enums.DigitalHumanStatus;
import com.lingying.digitalhuman.common.enums.VideoProjectStatus;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.core.entity.AssetDigitalHuman;
import com.lingying.digitalhuman.core.entity.VideoProject;
import com.lingying.digitalhuman.core.json.FailReasonCodec;
import com.lingying.digitalhuman.core.json.FailReasonDomain;
import com.lingying.digitalhuman.core.json.FailReasonPayload;
import com.lingying.digitalhuman.core.json.FailReasonTranslator;
import com.lingying.digitalhuman.core.mq.MqProducer;
import com.lingying.digitalhuman.core.mq.msg.SalesCreativeVideoTaskPayload;
import com.lingying.digitalhuman.core.mq.msg.VideoResultNotifyMsg;
import com.lingying.digitalhuman.common.sse.SseNotifyTargets;
import com.lingying.digitalhuman.core.salescreative.SalesCreativeConstants;
import com.lingying.digitalhuman.core.salescreative.SalesCreativePipelineCodec;
import com.lingying.digitalhuman.core.salescreative.SalesCreativePipelineContext;
import com.lingying.digitalhuman.integration.digitalhuman.dto.GenerateVideoCommand;
import com.lingying.digitalhuman.integration.digitalhuman.dto.IntegrationResult;
import com.lingying.digitalhuman.integration.digitalhuman.dto.SubmitTaskResult;
import com.lingying.digitalhuman.integration.digitalhuman.facade.DigitalHumanIntegrationFacade;
import com.lingying.digitalhuman.schedule.consumer.digitalhuman.DigitalHumanGenPipeline;
import com.lingying.digitalhuman.schedule.consumer.digitalhuman.DigitalHumanGenTaskSupport;
import com.lingying.digitalhuman.schedule.salescreative.dto.BrollVideoGenerateItem;
import com.lingying.digitalhuman.schedule.salescreative.dto.SalesBrollComposeInsert;
import com.lingying.digitalhuman.schedule.salescreative.SalesCreativeStaleRecovery;
import com.lingying.digitalhuman.schedule.salescreative.dto.SalesBrollGenerateRequest;
import com.lingying.digitalhuman.schedule.salescreative.dto.SalesBrollGenerateResult;
import com.lingying.digitalhuman.schedule.salescreative.service.SalesBrollService;
import com.lingying.digitalhuman.schedule.salescreative.service.SalesBrollVideoComposeService;
import com.lingying.digitalhuman.schedule.service.IAssetDigitalHumanService;
import com.lingying.digitalhuman.schedule.service.IVideoProjectService;
import com.lingying.digitalhuman.schedule.util.ScheduleLogUtils;
import com.lingying.digitalhuman.taskqueue.TaskQueueService;
import com.lingying.digitalhuman.taskqueue.TaskQueueTypes;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

/**
 * 销售创作台一体化编排：空镜分支 + 图生数字人口播分支 → FFmpeg 合成。
 */
@Slf4j
@Component
public class SalesCreativeOrchestrator {

    private static final DateTimeFormatter GENERATOR_TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String MAIN_BRANCH_RESUME_DEBOUNCE_PREFIX = "lingying:sales-creative:main-resume:";
    private static final String COMPOSE_RESUME_DEBOUNCE_PREFIX = "lingying:sales-creative:compose-resume:";
    private static final String BROLL_BRANCH_ACTIVE_PREFIX = "lingying:sales-creative:broll-active:";
    private static final String BROLL_BRANCH_SUPERSEDED_PREFIX = "lingying:sales-creative:broll-superseded:";

    @Resource
    private IVideoProjectService videoProjectService;
    @Resource
    private IAssetDigitalHumanService digitalHumanService;
    @Resource
    private SalesBrollService salesBrollService;
    @Resource
    private SalesBrollVideoComposeService salesBrollVideoComposeService;
    @Resource
    private DigitalHumanGenPipeline digitalHumanGenPipeline;
    @Resource
    private DigitalHumanIntegrationFacade digitalHumanIntegration;
    @Resource
    private MqProducer mqProducer;
    @Resource
    private RedissonClient redissonClient;
    @Resource
    private Executor mqConsumerExecutor;

    @Resource
    private VideoProjectGenTaskSupport genTaskSupport;
    @Resource
    private TaskQueueService taskQueueService;
    @Resource
    private VideoProjectDuixWaitTracker duixWaitTracker;

    @Value("${lingying.callback-url}")
    private String callbackUrl;
    @Value("${sales.creative.resume-debounce-seconds:30}")
    private int resumeDebounceSeconds;
    @Value("${sales.creative.stale-processing-minutes:10}")
    private int staleProcessingMinutes;
    @Value("${sales.creative.broll-branch-max-minutes:28}")
    private int brollBranchMaxMinutes;
    @Value("${sales.creative.broll-heartbeat-interval-ms:120000}")
    private long brollHeartbeatIntervalMs;

    /**
     * @return true 表示可 ACK；false 表示未获取锁，应保留 MQ 重试
     */
    public boolean start(SalesCreativeVideoTaskPayload payload) {
        Long projectId = payload.getProjectId();
        RLock lock = redissonClient.getLock(genTaskSupport.lockKey(projectId));
        boolean acquired = false;
        final String[] sseIdHolder = {payload.getSseId()};
        try {
            acquired = lock.tryLock(0, VideoProjectGenTaskSupport.LOCK_LEASE_MINUTES, TimeUnit.MINUTES);
            if (!acquired) {
                log.warn(">>>> 销售创作 {} 正在被其他流程处理，跳过 start 等待 MQ 重试", projectId);
                return false;
            }
            VideoProject project = requireSalesCreativeProject(projectId);
            if (isTerminal(project)) {
                return true;
            }
            SalesCreativePipelineContext ctx = loadContext(project);
            if (StrUtil.isBlank(ctx.getSseId())) {
                ctx.setSseId(payload.getSseId());
            }
            sseIdHolder[0] = ctx.getSseId();

            if (shouldSkipSalesCreativeStart(project, ctx)) {
                tryCompose(projectId);
                scheduleMainBranchResumeIfNeeded(projectId,
                        StrUtil.blankToDefault(ctx.getSseId(), payload.getSseId()), project, ctx);
                return true;
            }

            ctx.setStage(SalesCreativePipelineContext.STAGE_PROCESSING);
            persistContext(projectId, ctx);
            markProcessing(projectId);
            publishProgress(ctx.getSseId(), projectId, "销售创作任务已开始");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception e) {
            log.error(">>>> 销售创作 start 失败 projectId={}", projectId, e);
            failProject(projectId, payload.getSseId(), e.getMessage());
            return true;
        } finally {
            if (acquired && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }

        CompletableFuture.runAsync(() -> runBrollBranch(projectId), mqConsumerExecutor);
        CompletableFuture.runAsync(() -> runMainBranch(projectId, sseIdHolder[0]), mqConsumerExecutor);
        return true;
    }

    private boolean shouldSkipSalesCreativeStart(VideoProject project, SalesCreativePipelineContext ctx) {
        if (StrUtil.isNotBlank(project.getThirdpartyTaskId()) || ctx.isMainVideoReady()) {
            log.info(">>>> 销售创作 {} 口播已提交或已完成，跳过重复 start", project.getId());
            return true;
        }
        if (ctx.isBrollReady() && SalesCreativePipelineContext.STAGE_WAIT_MAIN_VIDEO.equals(ctx.getStage())) {
            log.info(">>>> 销售创作 {} 空镜已就绪，跳过重复 start 仅续跑", project.getId());
            return true;
        }
        if (SalesCreativePipelineContext.STAGE_COMPOSING.equals(ctx.getStage())
                || SalesCreativePipelineContext.STAGE_DONE.equals(ctx.getStage())) {
            return true;
        }
        if (SalesCreativePipelineContext.STAGE_PROCESSING.equals(ctx.getStage())) {
            if (SalesCreativeStaleRecovery.isStaleProcessing(project, ctx, staleProcessingMinutes)
                    && SalesCreativeStaleRecovery.needsBranchRecovery(project, ctx)) {
                log.warn(">>>> 销售创作 {} PROCESSING 超时无进展，不跳过 start 以重新拉起分支", project.getId());
                return false;
            }
            log.info(">>>> 销售创作 {} 已在处理中，跳过重复 start", project.getId());
            return true;
        }
        return false;
    }

    public void resume(Long projectId) {
        BizTraceContext.setSalesCreative(projectId, BizStep.SALES_ORCHESTRATE, null);
        try {
            log.info(">>>> 销售创作合成续跑 projectId={}", projectId);
            VideoProject project = videoProjectService.getById(projectId);
            if (project == null || isTerminal(project)) {
                return;
            }
            SalesCreativePipelineContext ctx = loadContext(project);
            relaunchStaleProcessingBranchesIfNeeded(projectId, project, ctx);
            tryCompose(projectId);
            scheduleMainBranchResumeIfNeeded(projectId, ctx.getSseId(), project, ctx);
        } finally {
            BizTraceContext.clear();
        }
    }

    /**
     * 仅触发合成续跑，不重拉空镜/口播分支（供「双就绪待合成」补偿使用，避免与进行中的空镜生成冲突）。
     */
    public void resumeComposeOnly(Long projectId) {
        BizTraceContext.setSalesCreative(projectId, BizStep.SALES_ORCHESTRATE, null);
        try {
            log.info(">>>> 销售创作合成续跑（仅合成） projectId={}", projectId);
            VideoProject project = videoProjectService.getById(projectId);
            if (project == null || isTerminal(project)) {
                return;
            }
            SalesCreativePipelineContext ctx = loadContext(project);
            if (!ctx.isBrollReady() || !ctx.isMainVideoReady()) {
                log.debug(">>>> 销售创作 {} 仅合成续跑：双就绪未满足 brollReady={} mainVideoReady={}",
                        projectId, ctx.isBrollReady(), ctx.isMainVideoReady());
                return;
            }
            if (SalesCreativePipelineContext.STAGE_COMPOSING.equals(ctx.getStage())
                    || SalesCreativePipelineContext.STAGE_DONE.equals(ctx.getStage())) {
                return;
            }
            tryCompose(projectId);
        } finally {
            BizTraceContext.clear();
        }
    }

    /** 空镜分支是否仍在执行（补偿/停滞续跑用于避免重复拉起）。 */
    public boolean isBrollGenerationInFlight(Long projectId) {
        if (projectId == null) {
            return false;
        }
        return redissonClient.getBucket(BROLL_BRANCH_ACTIVE_PREFIX + projectId).isExists();
    }

    /**
     * PROCESSING 超时且空镜/口播未就绪：强制重跑对应分支（与首次 start 一样可并行）。
     */
    private void relaunchStaleProcessingBranchesIfNeeded(Long projectId, VideoProject project,
                                                         SalesCreativePipelineContext ctx) {
        if (!SalesCreativeStaleRecovery.isStaleProcessing(project, ctx, staleProcessingMinutes)) {
            return;
        }
        if (!SalesCreativeStaleRecovery.needsBranchRecovery(project, ctx)) {
            return;
        }
        String sseId = StrUtil.blankToDefault(ctx.getSseId(), null);
        log.warn(">>>> 销售创作 {} PROCESSING 超时，强制续跑分支 brollReady={} mainVideoReady={} hasTaskId={}",
                projectId, ctx.isBrollReady(), ctx.isMainVideoReady(),
                StrUtil.isNotBlank(project.getThirdpartyTaskId()));
        publishProgress(sseId, projectId, "检测到任务停滞，正在自动续跑");
        if (!ctx.isBrollReady()) {
            if (isBrollGenerationInFlight(projectId)) {
                log.warn(">>>> 销售创作 {} 空镜分支仍在执行，跳过重复拉起", projectId);
            } else {
                CompletableFuture.runAsync(() -> runBrollBranch(projectId), mqConsumerExecutor);
            }
        }
        if (!ctx.isMainVideoReady() && StrUtil.isBlank(project.getThirdpartyTaskId())) {
            CompletableFuture.runAsync(() -> runMainBranch(projectId, sseId), mqConsumerExecutor);
        }
    }

    /**
     * 空镜已就绪但口播未提交/未完成时，补偿与 skip-start 路径需重新拉起口播分支。
     */
    private void scheduleMainBranchResumeIfNeeded(Long projectId, String sseId,
                                                  VideoProject project, SalesCreativePipelineContext ctx) {
        if (!needsMainBranchResume(project, ctx)) {
            return;
        }
        if (!markMainBranchResumeWindow(projectId)) {
            log.debug(">>>> 销售创作 {} 口播续跑防抖命中，跳过重复触发", projectId);
            return;
        }
        log.info(">>>> 销售创作 {} 口播未就绪，续跑口播分支 brollReady={} stage={}",
                projectId, ctx.isBrollReady(), ctx.getStage());
        CompletableFuture.runAsync(() -> runMainBranch(projectId, sseId), mqConsumerExecutor);
    }

    private static boolean needsMainBranchResume(VideoProject project, SalesCreativePipelineContext ctx) {
        if (ctx.isMainVideoReady()) {
            return false;
        }
        if (StrUtil.isNotBlank(project.getThirdpartyTaskId())) {
            return false;
        }
        // 口播分支与空镜分支并行独立，空镜未就绪不阻塞口播重跑
        return !SalesCreativePipelineContext.STAGE_COMPOSING.equals(ctx.getStage())
                && !SalesCreativePipelineContext.STAGE_DONE.equals(ctx.getStage())
                && !SalesCreativePipelineContext.STAGE_FAILED.equals(ctx.getStage());
    }

    public void onMainVideoReady(Long projectId, String mainVideoUrl) {
        if (projectId == null || StrUtil.isBlank(mainVideoUrl)) {
            return;
        }
        RLock lock = redissonClient.getLock(genTaskSupport.lockKey(projectId));
        boolean acquired = false;
        try {
            acquired = lock.tryLock(0, 15, TimeUnit.MINUTES);
            if (!acquired) {
                mqProducer.send(MqTopicConstants.SALES_CREATIVE_RESUME_TASK,
                        JSON.toJSONString(taskPayload(projectId, null)));
                return;
            }
            VideoProject project = requireSalesCreativeProject(projectId);
            if (isTerminal(project)) {
                return;
            }
            SalesCreativePipelineContext ctx = loadContext(project);
            duixWaitTracker.clear(projectId, "main_video_ready");
            ctx.setMainVideoReady(true);
            ctx.setMainVideoUrl(mainVideoUrl.trim());
            ctx.setStage(SalesCreativePipelineContext.STAGE_WAIT_BROLL);
            persistContext(projectId, ctx);
            publishProgress(ctx.getSseId(), projectId, "口播视频已生成，等待空镜合成");
            tryComposeInternal(projectId, project, loadContext(project));
        } catch (Exception e) {
            log.error(">>>> 销售创作口播就绪处理失败 projectId={}", projectId, e);
            failProject(projectId, null, e.getMessage());
        } finally {
            if (acquired && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private void runBrollBranch(Long projectId) {
        BizTraceContext.setSalesCreative(projectId, BizStep.SALES_BROLL, null);
        if (!markBrollBranchActive(projectId)) {
            log.warn(">>>> 销售创作空镜分支已在执行，跳过重复拉起 projectId={}", projectId);
            BizTraceContext.clear();
            return;
        }
        final Thread heartbeat = startBrollHeartbeat(projectId);
        try {
            VideoProject project = requireSalesCreativeProject(projectId);
            if (isTerminal(project)) {
                return;
            }
            SalesBrollGenerateRequest request = new SalesBrollGenerateRequest();
            request.setScriptText(project.getScriptText());

            SalesBrollGenerateResult result;
            try {
                result = CompletableFuture
                        .supplyAsync(() -> salesBrollService.planAndGenerate(request), mqConsumerExecutor)
                        .get(brollBranchMaxMinutes, TimeUnit.MINUTES);
            } catch (TimeoutException te) {
                log.warn(">>>> 销售创作空镜分支总超时 projectId={} maxMinutes={}", projectId, brollBranchMaxMinutes);
                degradeBrollAndTryCompose(projectId, "空镜生成超时，将交付无空镜版本");
                return;
            } catch (ExecutionException ee) {
                Throwable cause = ee.getCause() != null ? ee.getCause() : ee;
                throw new RuntimeException(cause);
            }

            if (isBrollBranchSuperseded(projectId)) {
                log.warn(">>>> 销售创作空镜分支结果已过期（已降级），忽略落库 projectId={}", projectId);
                tryCompose(projectId);
                return;
            }

            List<SalesCreativePipelineContext.SalesCreativeBrollInsert> inserts = buildBrollInserts(result);
            SalesCreativePipelineContext ctx = loadContext(project);
            if (inserts.isEmpty()) {
                log.warn(">>>> 销售创作空镜全部失败，降级为无空镜合成 projectId={}", projectId);
                ctx.setBrollReady(true);
                ctx.setBrollInserts(Collections.emptyList());
                ctx.setStage(SalesCreativePipelineContext.STAGE_WAIT_MAIN_VIDEO);
                persistContext(projectId, ctx);
                publishProgress(ctx.getSseId(), projectId, "空镜生成失败，将交付无空镜版本");
                tryCompose(projectId);
                return;
            }

            ctx.setBrollReady(true);
            ctx.setBrollInserts(inserts);
            ctx.setStage(SalesCreativePipelineContext.STAGE_WAIT_MAIN_VIDEO);
            persistContext(projectId, ctx);
            publishProgress(ctx.getSseId(), projectId, "空镜素材已就绪");
            tryCompose(projectId);
        } catch (Exception e) {
            log.error(">>>> 销售创作空镜分支异常，降级为无空镜交付 projectId={}", projectId, e);
            degradeBrollAndTryCompose(projectId,
                    "空镜生成异常，将交付无空镜版本: " + StrUtil.blankToDefault(e.getMessage(), "未知错误"));
        } finally {
            heartbeat.interrupt();
            clearBrollBranchActive(projectId);
            BizTraceContext.clear();
        }
    }

    private static List<SalesCreativePipelineContext.SalesCreativeBrollInsert> buildBrollInserts(
            SalesBrollGenerateResult result) {
        List<SalesCreativePipelineContext.SalesCreativeBrollInsert> inserts = new ArrayList<>();
        if (result == null || result.getGeneratedVideos() == null) {
            return inserts;
        }
        for (BrollVideoGenerateItem item : result.getGeneratedVideos()) {
            if (!"success".equals(item.getStatus()) || StrUtil.isBlank(item.getVideoUrl())) {
                continue;
            }
            SalesCreativePipelineContext.SalesCreativeBrollInsert insert =
                    new SalesCreativePipelineContext.SalesCreativeBrollInsert();
            insert.setShotId(item.getShotId());
            insert.setBrollVideoUrl(item.getVideoUrl());
            insert.setScriptAnchor(item.getScriptAnchor());
            inserts.add(insert);
        }
        return inserts;
    }

    private void degradeBrollAndTryCompose(Long projectId, String progressMsg) {
        markBrollBranchSuperseded(projectId);
        VideoProject project = requireSalesCreativeProject(projectId);
        if (isTerminal(project)) {
            return;
        }
        SalesCreativePipelineContext ctx = loadContext(project);
        ctx.setBrollReady(true);
        ctx.setBrollInserts(Collections.emptyList());
        ctx.setStage(ctx.isMainVideoReady()
                ? SalesCreativePipelineContext.STAGE_PROCESSING
                : SalesCreativePipelineContext.STAGE_WAIT_MAIN_VIDEO);
        persistContext(projectId, ctx);
        publishProgress(ctx.getSseId(), projectId, progressMsg);
        tryCompose(projectId);
    }

    private Thread startBrollHeartbeat(Long projectId) {
        long intervalMs = Math.max(30_000L, brollHeartbeatIntervalMs);
        Thread heartbeat = new Thread(() -> {
            while (!Thread.currentThread().isInterrupted()) {
                try {
                    Thread.sleep(intervalMs);
                    videoProjectService.update(new LambdaUpdateWrapper<VideoProject>()
                            .eq(VideoProject::getId, projectId)
                            .set(VideoProject::getUpdatedAt, LocalDateTime.now()));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (Exception ignored) {
                    // 心跳失败不影响主流程
                }
            }
        }, "broll-heartbeat-" + projectId);
        heartbeat.setDaemon(true);
        heartbeat.start();
        return heartbeat;
    }

    private boolean markBrollBranchActive(Long projectId) {
        return redissonClient.getBucket(BROLL_BRANCH_ACTIVE_PREFIX + projectId)
                .setIfAbsent("1", Duration.ofHours(2));
    }

    private void clearBrollBranchActive(Long projectId) {
        redissonClient.getBucket(BROLL_BRANCH_ACTIVE_PREFIX + projectId).delete();
    }

    private void markBrollBranchSuperseded(Long projectId) {
        redissonClient.getBucket(BROLL_BRANCH_SUPERSEDED_PREFIX + projectId)
                .set("1", Duration.ofHours(2));
    }

    private boolean isBrollBranchSuperseded(Long projectId) {
        return redissonClient.getBucket(BROLL_BRANCH_SUPERSEDED_PREFIX + projectId).isExists();
    }

    private void runMainBranch(Long projectId, String sseId) {
        Long digitalHumanId = null;
        RLock dhLock = null;
        boolean dhLockAcquired = false;
        BizTraceContext.setSalesCreative(projectId, BizStep.SALES_DH_SUBMIT, null);
        // 心跳：resumeFromCurrentState 可能阻塞 60 分钟（图生视频轮询），
        // 定期刷新 VideoProject.updatedAt 防止补偿扫描误判为卡住
        final Thread heartbeat = new Thread(() -> {
            while (!Thread.currentThread().isInterrupted()) {
                try {
                    Thread.sleep(300_000); // 每 5 分钟刷新一次
                    videoProjectService.update(new LambdaUpdateWrapper<VideoProject>()
                            .eq(VideoProject::getId, projectId)
                            .set(VideoProject::getUpdatedAt, LocalDateTime.now()));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (Exception ignored) {
                    // 心跳失败不影响主流程
                }
            }
        }, "dh-heartbeat-" + projectId);
        heartbeat.setDaemon(true);
        try {
            VideoProject project = requireSalesCreativeProject(projectId);
            if (isTerminal(project)) {
                return;
            }
            digitalHumanId = project.getDigitalHumanId();
            BizTraceContext.setSalesCreative(projectId, BizStep.SALES_DH_SUBMIT, digitalHumanId);
            if (digitalHumanId == null) {
                throw BusinessException.error("作品未关联数字人");
            }

            dhLock = redissonClient.getLock(LockKeyConstants.DH_GEN_COMPENSATE.formatted(digitalHumanId));
            // Watchdog 模式（leaseTime=-1）：锁不会因内部 resumeFromCurrentState 长时间阻塞（最长 60+ 分钟）而过期。
            // 任务完成后 finally 块会 unlock()，不会永久持有。
            dhLockAcquired = dhLock.tryLock(10, -1, TimeUnit.SECONDS);
            if (!dhLockAcquired) {
                log.warn(">>>> 销售创作 {} 数字人 {} 正在被其他流程处理（10s 内未获取到锁），等待后续补偿/MQ 续跑",
                        projectId, digitalHumanId);
                return;
            }

            AssetDigitalHuman dh = digitalHumanService.getById(digitalHumanId);
            if (dh == null) {
                throw BusinessException.error("数字人不存在");
            }
            if (isDigitalHumanFailed(dh)) {
                log.warn(">>>> 销售创作 {} 口播分支前置检查：数字人已失败，直接结束并标记作品失败 dhId={} dhState={}",
                        projectId, digitalHumanId, describeDhState(dh));
                failProject(projectId, sseId, "关联数字人生成失败，请重试数字人后再生成作品");
                return;
            }
            if (DigitalHumanGenPipeline.isGenerationComplete(dh)) {
                log.info(">>>> 销售创作 {} 口播分支前置检查：数字人已就绪，直接提交口播 dhId={} dhState={}",
                        projectId, digitalHumanId, describeDhState(dh));
                continueMainBranchAfterDigitalHumanReady(projectId, sseId, digitalHumanId);
                return;
            }

            String resumeStage = safeResolveResumeStage(dh);
            log.info(">>>> 销售创作 {} 口播分支准备续跑数字人 dhId={} resumeStage={} dhState={}",
                    projectId, digitalHumanId, resumeStage, describeDhState(dh));

            String taskId = String.valueOf(digitalHumanId);
            heartbeat.start();
            try {
                digitalHumanGenPipeline.resumeFromCurrentState(dh, project.getUserId(), taskId, sseId);
            } finally {
                heartbeat.interrupt();
            }
            continueMainBranchAfterDigitalHumanReady(projectId, sseId, digitalHumanId);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            heartbeat.interrupt();
            log.warn(">>>> 销售创作口播分支被中断 projectId={} dhId={}", projectId, digitalHumanId);
        } catch (Exception e) {
            if (digitalHumanId != null && isDigitalHumanReady(digitalHumanId)) {
                log.warn(">>>> 销售创作 {} 口播分支异常但数字人已就绪，继续提交口播: {}",
                        projectId, e.getMessage());
                try {
                    continueMainBranchAfterDigitalHumanReady(projectId, sseId, digitalHumanId);
                    return;
                } catch (Exception continueEx) {
                    log.error(">>>> 销售创作 {} 数字人就绪后续跑失败", projectId, continueEx);
                    failProject(projectId, sseId, continueEx.getMessage());
                    return;
                }
            }
            if (DigitalHumanGenTaskSupport.isLikelyConcurrentConflict(e.getMessage())) {
                AssetDigitalHuman freshDh = digitalHumanId != null ? digitalHumanService.getById(digitalHumanId) : null;
                log.warn(">>>> 销售创作 {} 口播分支并发冲突，暂不标记失败: msg={}, dhId={}, dhState={}",
                        projectId, e.getMessage(), digitalHumanId, describeDhState(freshDh));
                if (isDigitalHumanFailed(freshDh)) {
                    failProject(projectId, sseId, "关联数字人生成失败，请重试数字人后再生成作品");
                    return;
                }
                scheduleResume(projectId);
                return;
            }
            log.error(">>>> 销售创作口播分支失败 projectId={} dhId={}", projectId, digitalHumanId, e);
            failProject(projectId, sseId, e.getMessage());
        } finally {
            if (dhLockAcquired && dhLock != null && dhLock.isHeldByCurrentThread()) {
                dhLock.unlock();
            }
            heartbeat.interrupt();
            BizTraceContext.clear();
        }
    }

    private void continueMainBranchAfterDigitalHumanReady(Long projectId, String sseId, Long digitalHumanId)
            throws Exception {
        AssetDigitalHuman dh = digitalHumanService.getById(digitalHumanId);
        if (dh == null || StrUtil.isBlank(dh.getThirdpartyId())) {
            throw BusinessException.error("数字人生成未完成，缺少第三方 ID");
        }

        videoProjectService.update(new LambdaUpdateWrapper<VideoProject>()
                .eq(VideoProject::getId, projectId)
                .set(VideoProject::getThirdpartyDhId, dh.getThirdpartyId())
                .set(VideoProject::getDhProviderCode, dh.getDhProviderCode()));

        submitMainGenVideo(projectId, sseId);
    }

    private boolean isDigitalHumanReady(Long digitalHumanId) {
        AssetDigitalHuman dh = digitalHumanService.getById(digitalHumanId);
        return DigitalHumanGenPipeline.isGenerationComplete(dh);
    }

    private boolean isDigitalHumanFailed(AssetDigitalHuman dh) {
        if (dh == null || dh.getStatus() == null) {
            return false;
        }
        return Objects.equals(dh.getStatus(), DigitalHumanStatus.FAILURE.getCode())
                || Objects.equals(dh.getStatus(), DigitalHumanStatus.AUTH_FAILURE.getCode());
    }

    private String describeDhState(AssetDigitalHuman dh) {
        if (dh == null) {
            return "null";
        }
        return "status=%s,thirdpartyIdPresent=%s,trainingVideoUrlPresent=%s,volcTaskCodePresent=%s".formatted(
                dh.getStatus(),
                StrUtil.isNotBlank(dh.getThirdpartyId()),
                StrUtil.isNotBlank(dh.getTrainingVideoUrl()),
                StrUtil.isNotBlank(dh.getThirdpartyVideoTaskCode()));
    }

    private String safeResolveResumeStage(AssetDigitalHuman dh) {
        try {
            return String.valueOf(digitalHumanGenPipeline.resolveResumeStage(dh));
        } catch (Exception e) {
            return "UNKNOWN(" + StrUtil.blankToDefault(e.getMessage(), "resolve-failed") + ")";
        }
    }

    private void submitMainGenVideo(Long projectId, String sseId) throws Exception {
        RLock lock = redissonClient.getLock(genTaskSupport.lockKey(projectId));
        boolean acquired = false;
        try {
            acquired = lock.tryLock(0, VideoProjectGenTaskSupport.LOCK_LEASE_MINUTES, TimeUnit.MINUTES);
            if (!acquired) {
                log.warn(">>>> 销售创作口播提交锁未获取 projectId={}，等待补偿/MQ 重试", projectId);
                return;
            }
            VideoProject project = videoProjectService.getById(projectId);
            if (project == null || isTerminal(project)) {
                return;
            }
            if (genTaskSupport.shouldSkipSubmitAndAck(project, projectId)) {
                return;
            }
            String modelId = project.getThirdpartyDhId();
            String resultAudioUrl = project.getResultAudioUrl();
            String text = project.getScriptText();
            if (StrUtil.isBlank(modelId) || StrUtil.isBlank(resultAudioUrl) || StrUtil.isBlank(text)) {
                throw BusinessException.error("口播合成参数不完整");
            }

            String instruct = StrUtil.blankToDefault(project.getEmotionalTone(), project.getVoiceTone());
            GenerateVideoCommand.GenerateVideoCommandBuilder builder = GenerateVideoCommand.builder()
                    .modelId(modelId)
                    .referenceAudioUrl(resultAudioUrl)
                    .text(text)
                    .instruct(StrUtil.isNotBlank(instruct) ? instruct : null)
                    .callbackUrl("%s/%s".formatted(callbackUrl,
                            "duix/video-generate-result?sseId=%s&videoProjectId=%s".formatted(
                                    URLEncoder.encode(StrUtil.blankToDefault(sseId, ""), StandardCharsets.UTF_8),
                                    projectId)));
            if (project.getVoiceSpeed() != null) {
                builder.speed(project.getVoiceSpeed().stripTrailingZeros().toPlainString());
            }

            IntegrationResult<SubmitTaskResult> videoResp =
                    digitalHumanIntegration.generateVideo(project.getDhProviderCode(), builder.build());
            SubmitTaskResult submit = videoResp.requireData("口播视频任务提交失败");
            String thirdpartyTaskId = StrUtil.blankToDefault(submit.getTaskCode(), submit.getTaskId());

            boolean updated = videoProjectService.update(new LambdaUpdateWrapper<VideoProject>()
                    .eq(VideoProject::getId, projectId)
                    .in(VideoProject::getStatus, Arrays.asList(
                            VideoProjectStatus.QUEUED.getCode(),
                            VideoProjectStatus.PROCESSING.getCode()))
                    .and(w -> w.isNull(VideoProject::getThirdpartyTaskId)
                            .or()
                            .eq(VideoProject::getThirdpartyTaskId, ""))
                    .set(VideoProject::getThirdpartyTaskId, thirdpartyTaskId));
            if (!updated) {
                log.warn(">>>> 销售创作 Duix 任务 ID 未写入 projectId={} taskId={}，未设置视频作品 duix-wait 标记，补偿将依赖 updatedAt 兜底",
                        projectId, ScheduleLogUtils.truncate(thirdpartyTaskId, 36));
            } else {
                duixWaitTracker.markWaiting(projectId, thirdpartyTaskId);
            }
            log.info(">>>> 销售创作口播已提交 Duix projectId={} taskId={}", projectId,
                    ScheduleLogUtils.truncate(thirdpartyTaskId, 120));
        } finally {
            if (acquired && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private void tryCompose(Long projectId) {
        RLock lock = redissonClient.getLock(genTaskSupport.lockKey(projectId));
        boolean acquired = false;
        try {
            acquired = lock.tryLock(0, 30, TimeUnit.MINUTES);
            if (!acquired) {
                log.warn(">>>> 销售创作合成锁未获取 projectId={}，稍后重试续跑", projectId);
                VideoProject pending = videoProjectService.getById(projectId);
                if (pending != null && !isTerminal(pending)) {
                    SalesCreativePipelineContext pendingCtx = loadContext(pending);
                    if (pendingCtx.isBrollReady() && pendingCtx.isMainVideoReady()) {
                        scheduleComposeResume(projectId);
                    } else {
                        scheduleResume(projectId);
                    }
                }
                return;
            }
            VideoProject project = requireSalesCreativeProject(projectId);
            if (isTerminal(project)) {
                return;
            }
            tryComposeInternal(projectId, project, loadContext(project));
        } catch (Exception e) {
            log.error(">>>> 销售创作合成调度失败 projectId={}", projectId, e);
            failProject(projectId, null, e.getMessage());
        } finally {
            if (acquired && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private void tryComposeInternal(Long projectId, VideoProject project, SalesCreativePipelineContext ctx) {
        if (!ctx.isBrollReady() || !ctx.isMainVideoReady()) {
            log.info(">>>> 销售创作合成等待 projectId={} brollReady={} mainVideoReady={}",
                    projectId, ctx.isBrollReady(), ctx.isMainVideoReady());
            return;
        }
        if (SalesCreativePipelineContext.STAGE_COMPOSING.equals(ctx.getStage())
                || SalesCreativePipelineContext.STAGE_DONE.equals(ctx.getStage())) {
            return;
        }
        if (ctx.getBrollInserts() == null || ctx.getBrollInserts().isEmpty()) {
            // 空镜为空（超时/降级）：跳过 FFmpeg 合成，直接使用口播成片作为最终视频
            log.warn(">>>> 销售创作空镜为空，跳过合成直接交付主视频 projectId={}", projectId);
            String fallbackUrl = StrUtil.blankToDefault(ctx.getMainVideoUrl(), project.getVideoUrl());
            if (StrUtil.isBlank(fallbackUrl)) {
                failProject(projectId, ctx.getSseId(), "口播成片 URL 为空");
                return;
            }
            ctx.setStage(SalesCreativePipelineContext.STAGE_DONE);
            persistContext(projectId, ctx);

            videoProjectService.update(new LambdaUpdateWrapper<VideoProject>()
                    .eq(VideoProject::getId, projectId)
                    .set(VideoProject::getVideoUrl, fallbackUrl)
                    .set(VideoProject::getStatus, VideoProjectStatus.SUCCESS.getCode())
                    .set(VideoProject::getReason, null));

            publishSuccess(ctx.getSseId(), projectId, fallbackUrl);
            taskQueueService.settle(TaskQueueTypes.COMPOSE_VIDEO, projectId, true);
            log.info(">>>> 销售创作一体化任务完成（无空镜） projectId={} url={}", projectId,
                    ScheduleLogUtils.maskUrl(fallbackUrl, 200));
            return;
        }
        String mainUrl = StrUtil.blankToDefault(ctx.getMainVideoUrl(), project.getVideoUrl());
        if (StrUtil.isBlank(mainUrl)) {
            failProject(projectId, ctx.getSseId(), "口播成片 URL 为空");
            return;
        }

        ctx.setStage(SalesCreativePipelineContext.STAGE_COMPOSING);
        persistContext(projectId, ctx);
        publishProgress(ctx.getSseId(), projectId, "正在合成最终视频");
        BizTraceContext.setSalesCreative(projectId, BizStep.SALES_FFMPEG, project.getDigitalHumanId());

        int fps = ctx.getTimelineFps() != null && ctx.getTimelineFps() > 0 ? ctx.getTimelineFps() : 30;
        List<SalesBrollComposeInsert> inserts = ctx.getBrollInserts().stream().map(this::toComposeInsert)
                .collect(Collectors.toList());
        String composedUrl = salesBrollVideoComposeService.composeToUrl(
                mainUrl, project.getScriptText(), fps, inserts);

        ctx.setStage(SalesCreativePipelineContext.STAGE_DONE);
        persistContext(projectId, ctx);

        videoProjectService.update(new LambdaUpdateWrapper<VideoProject>()
                .eq(VideoProject::getId, projectId)
                .set(VideoProject::getVideoUrl, composedUrl)
                .set(VideoProject::getStatus, VideoProjectStatus.SUCCESS.getCode())
                .set(VideoProject::getReason, null));

        publishSuccess(ctx.getSseId(), projectId, composedUrl);
        taskQueueService.settle(TaskQueueTypes.COMPOSE_VIDEO, projectId, true);
        log.info(">>>> 销售创作一体化任务完成 projectId={} url={}", projectId,
                ScheduleLogUtils.maskUrl(composedUrl, 200));
    }

    public void failProject(Long projectId, String sseId, String errorMsg) {
        FailReasonPayload failPayload = FailReasonTranslator.translateSystemReason(
                StrUtil.blankToDefault(errorMsg, "销售创作任务失败"), FailReasonDomain.VIDEO_PROJECT);
        VideoProject project = videoProjectService.getById(projectId);
        if (project == null) {
            return;
        }
        if (isTerminal(project)) {
            return;
        }
        duixWaitTracker.clear(projectId, "fail_project:" + ScheduleLogUtils.truncate(errorMsg, 80));
        SalesCreativePipelineContext ctx = loadContext(project);
        ctx.setStage(SalesCreativePipelineContext.STAGE_FAILED);
        if (StrUtil.isNotBlank(sseId)) {
            ctx.setSseId(sseId);
        }
        persistContext(projectId, ctx);

        videoProjectService.update(new LambdaUpdateWrapper<VideoProject>()
                .eq(VideoProject::getId, projectId)
                .in(VideoProject::getStatus, Arrays.asList(
                        VideoProjectStatus.QUEUED.getCode(),
                        VideoProjectStatus.PROCESSING.getCode()))
                .set(VideoProject::getStatus, VideoProjectStatus.FAILURE.getCode())
                .set(VideoProject::getReason, FailReasonCodec.toJson(
                        failPayload.getUserReason(), failPayload.getSystemFailReason())));

        String notifySseId = StrUtil.blankToDefault(sseId, ctx.getSseId());
        publishFailure(notifySseId, projectId, failPayload);
        taskQueueService.settle(TaskQueueTypes.COMPOSE_VIDEO, projectId, false);
    }

    private SalesBrollComposeInsert toComposeInsert(SalesCreativePipelineContext.SalesCreativeBrollInsert src) {
        SalesBrollComposeInsert insert = new SalesBrollComposeInsert();
        insert.setShotId(src.getShotId());
        insert.setBrollVideoUrl(src.getBrollVideoUrl());
        insert.setScriptAnchor(src.getScriptAnchor());
        return insert;
    }

    private VideoProject requireSalesCreativeProject(Long projectId) {
        VideoProject project = videoProjectService.getById(projectId);
        if (project == null) {
            throw BusinessException.error("视频作品不存在");
        }
        if (!Objects.equals(project.getCreateType(), VideoProjectCreateType.SALES_CREATIVE)) {
            throw BusinessException.error("非销售创作作品");
        }
        return project;
    }

    private static boolean isTerminal(VideoProject project) {
        Integer status = project.getStatus();
        return Objects.equals(status, VideoProjectStatus.SUCCESS.getCode())
                || Objects.equals(status, VideoProjectStatus.FAILURE.getCode());
    }

    /**
     * 始终从 DB 读取最新 pipeline_context，避免并行分支（空镜/口播回调）互相覆盖中间态。
     */
    private SalesCreativePipelineContext loadContext(VideoProject project) {
        if (project == null || project.getId() == null) {
            return new SalesCreativePipelineContext();
        }
        VideoProject fresh = videoProjectService.getById(project.getId());
        return SalesCreativePipelineCodec.parse(fresh != null ? fresh.getPipelineContext() : null);
    }

    private void persistContext(Long projectId, SalesCreativePipelineContext incoming) {
        VideoProject fresh = videoProjectService.getById(projectId);
        SalesCreativePipelineContext latest = SalesCreativePipelineCodec.parse(
                fresh != null ? fresh.getPipelineContext() : null);
        SalesCreativePipelineContext merged = SalesCreativePipelineCodec.mergeProgress(latest, incoming);
        videoProjectService.update(new LambdaUpdateWrapper<VideoProject>()
                .eq(VideoProject::getId, projectId)
                .set(VideoProject::getPipelineContext, SalesCreativePipelineCodec.toJson(merged)));
    }

    private void scheduleResume(Long projectId) {
        if (!markResumeDebounce(MAIN_BRANCH_RESUME_DEBOUNCE_PREFIX + projectId, resumeDebounceSeconds)) {
            log.debug(">>>> 销售创作 {} 总体续跑防抖命中，跳过重复MQ投递", projectId);
            return;
        }
        sendResumeMq(projectId);
    }

    /** 双就绪待合成：更短防抖，避免补偿持锁导致合成长期挂起。 */
    private void scheduleComposeResume(Long projectId) {
        if (!markResumeDebounce(COMPOSE_RESUME_DEBOUNCE_PREFIX + projectId, 5)) {
            log.debug(">>>> 销售创作 {} 合成续跑防抖命中，跳过重复MQ投递", projectId);
            return;
        }
        sendResumeMq(projectId);
    }

    private void sendResumeMq(Long projectId) {
        try {
            VideoProject project = videoProjectService.getById(projectId);
            if (project == null) {
                return;
            }
            SalesCreativePipelineContext ctx = loadContext(project);
            mqProducer.send(MqTopicConstants.SALES_CREATIVE_RESUME_TASK,
                    JSON.toJSONString(taskPayload(projectId, ctx.getSseId())));
        } catch (Exception e) {
            log.warn(">>>> 销售创作合成续跑 MQ 投递失败 projectId={}", projectId, e);
        }
    }

    private boolean markResumeDebounce(String key, int debounceSeconds) {
        int seconds = Math.max(1, debounceSeconds);
        return redissonClient.getBucket(key).setIfAbsent("1", Duration.ofSeconds(seconds));
    }

    private void markProcessing(Long projectId) {
        LocalDateTime now = LocalDateTime.now();
        videoProjectService.update(new LambdaUpdateWrapper<VideoProject>()
                .eq(VideoProject::getId, projectId)
                .eq(VideoProject::getStatus, VideoProjectStatus.QUEUED.getCode())
                .set(VideoProject::getStatus, VideoProjectStatus.PROCESSING.getCode())
                .set(VideoProject::getGeneratorStartTime, now));
        taskQueueService.markProcessing(TaskQueueTypes.COMPOSE_VIDEO, projectId);
    }

    private void enrichGeneratorTiming(VideoResultNotifyMsg notify, VideoProject project) {
        if (notify == null || project == null) {
            return;
        }
        Long totalTime = project.getGeneratorTotalTime();
        if (totalTime == null || totalTime <= 0) {
            totalTime = SalesCreativeConstants.DEFAULT_GENERATOR_TOTAL_SECONDS;
        }
        notify.setGeneratorTotalTime(totalTime);
        if (project.getGeneratorStartTime() != null) {
            notify.setGeneratorStartTime(project.getGeneratorStartTime().format(GENERATOR_TIME_FORMAT));
        }
    }

    private void publishProgress(String sseId, Long projectId, String message) {
        VideoProject project = videoProjectService.getById(projectId);
        Long userId = project != null ? project.getUserId() : null;
        if (!SseNotifyTargets.canPush(userId, sseId)) {
            return;
        }
        VideoResultNotifyMsg notify = new VideoResultNotifyMsg();
        notify.setTaskId(String.valueOf(projectId));
        notify.setUserId(userId);
        notify.setSseId(sseId);
        notify.setStatus(VideoProjectStatus.PROCESSING.getCode());
        notify.setReason(message);
        enrichGeneratorTiming(notify, project);
        redissonClient.getTopic(MqTopicConstants.VIDEO_FAST_GENERATION_RESULT)
                .publish(JSON.toJSONString(notify));
    }

    private void publishSuccess(String sseId, Long projectId, String videoUrl) {
        VideoProject project = videoProjectService.getById(projectId);
        Long userId = project != null ? project.getUserId() : null;
        if (!SseNotifyTargets.canPush(userId, sseId)) {
            return;
        }
        VideoResultNotifyMsg notify = new VideoResultNotifyMsg();
        notify.setTaskId(String.valueOf(projectId));
        notify.setUserId(userId);
        notify.setSseId(sseId);
        notify.setStatus(VideoProjectStatus.SUCCESS.getCode());
        notify.setVideoUrl(videoUrl);
        notify.setReason("销售创作视频生成成功");
        enrichGeneratorTiming(notify, project);
        redissonClient.getTopic(MqTopicConstants.VIDEO_FAST_GENERATION_RESULT)
                .publish(JSON.toJSONString(notify));
    }

    private void publishFailure(String sseId, Long projectId, FailReasonPayload failPayload) {
        VideoProject project = videoProjectService.getById(projectId);
        Long userId = project != null ? project.getUserId() : null;
        if (!SseNotifyTargets.canPush(userId, sseId)) {
            return;
        }
        VideoResultNotifyMsg notify = new VideoResultNotifyMsg();
        notify.setTaskId(String.valueOf(projectId));
        notify.setUserId(userId);
        notify.setSseId(sseId);
        notify.setStatus(VideoProjectStatus.FAILURE.getCode());
        notify.setReason(failPayload.getUserReason());
        notify.setReasonDetail(failPayload.getSystemFailReason());
        enrichGeneratorTiming(notify, project);
        redissonClient.getTopic(MqTopicConstants.VIDEO_FAST_GENERATION_RESULT)
                .publish(JSON.toJSONString(notify));
        log.warn(">>>> 销售创作 {} 失败已广播 SSE userReason={}, reasonDetail={}",
                projectId, failPayload.getUserReason(),
                ScheduleLogUtils.truncate(failPayload.getSystemFailReason(), 200));
    }

    private static SalesCreativeVideoTaskPayload taskPayload(Long projectId, String sseId) {
        SalesCreativeVideoTaskPayload payload = new SalesCreativeVideoTaskPayload();
        payload.setProjectId(projectId);
        payload.setSseId(sseId);
        return payload;
    }

    private boolean markMainBranchResumeWindow(Long projectId) {
        String key = MAIN_BRANCH_RESUME_DEBOUNCE_PREFIX + projectId;
        var bucket = redissonClient.getBucket(key);
        return bucket.setIfAbsent("1", Duration.ofSeconds(Math.max(5, resumeDebounceSeconds)));
    }
}
