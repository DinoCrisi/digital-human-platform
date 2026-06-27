package com.lingying.digitalhuman.schedule.consumer.video;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.lingying.digitalhuman.common.constant.VideoProjectCreateType;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.common.trace.BizRootType;
import com.lingying.digitalhuman.common.trace.BizStep;
import com.lingying.digitalhuman.common.trace.BizTraceContext;
import com.lingying.digitalhuman.common.sse.SseNotifyTargets;
import com.lingying.digitalhuman.core.entity.VideoProject;
import com.lingying.digitalhuman.core.json.FailReasonCodec;
import com.lingying.digitalhuman.core.json.FailReasonDomain;
import com.lingying.digitalhuman.core.json.FailReasonPayload;
import com.lingying.digitalhuman.core.json.FailReasonTranslator;
import com.lingying.digitalhuman.core.mq.MqAck;
import com.lingying.digitalhuman.core.mq.MqListener;
import com.lingying.digitalhuman.core.mq.MqMessage;
import com.lingying.digitalhuman.core.mq.msg.VideoGenerationTaskPayload;
import com.lingying.digitalhuman.core.mq.msg.VideoResultNotifyMsg;
import com.lingying.digitalhuman.integration.digitalhuman.facade.DigitalHumanIntegrationFacade;
import com.lingying.digitalhuman.integration.digitalhuman.dto.GenerateVideoCommand;
import com.lingying.digitalhuman.integration.digitalhuman.dto.IntegrationResult;
import com.lingying.digitalhuman.integration.digitalhuman.dto.SubmitTaskResult;
import com.lingying.digitalhuman.schedule.service.IVideoProjectService;
import com.lingying.digitalhuman.schedule.util.ScheduleLogUtils;
import com.lingying.digitalhuman.taskqueue.TaskQueueService;
import com.lingying.digitalhuman.taskqueue.TaskQueueTypeResolver;
import com.lingying.digitalhuman.taskqueue.TaskQueueTypes;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

/**
 * 视频合成常规创作
 * @since: 2026/5/14
 */
@Slf4j
@Component
public class VideoProjectTaskConsumer {

    @Resource
    private IVideoProjectService videoProjectService;

    @Resource
    private DigitalHumanIntegrationFacade digitalHumanIntegration;

    @Resource
    private Executor mqConsumerExecutor;

    @Resource
    private RedissonClient redissonClient;

    @Resource
    private VideoProjectGenTaskSupport genTaskSupport;
    @Resource
    private TaskQueueService taskQueueService;
    @Resource
    private VideoProjectDuixWaitTracker duixWaitTracker;

    @Value("${lingying.callback-url}")
    private String callbackUrl;

    /**
     * 消费者 处理视频常规生成任务
     */
    @MqListener(topic = MqTopicConstants.VIDEO_GENERATION_TASK, group = "video-generation", batchSize = 10)
    public void handleGenerationTask(List<MqMessage<String>> messages) { // 【修复】改名避免误导
        if (messages == null || messages.isEmpty()) return;

        log.info(">>>> 收到常规创作视频生成任务，本批次共 {} 条", messages.size());
        List<CompletableFuture<Void>> futures = new ArrayList<>();

        for (MqMessage<String> message : messages) {
            if (StrUtil.isBlank(message.getPayload())) continue;

            VideoGenerationTaskPayload payload = JSON.parseObject(message.getPayload(), VideoGenerationTaskPayload.class);

            // 提交到线程池异步处理单个任务
            CompletableFuture<Void> future = CompletableFuture.runAsync(BizTraceContext.wrap(() -> {
                try {
                    // 1. 执行核心逻辑，并根据返回值决定是否执行 ACK
                    boolean shouldAck = processSingleGenerationTask(payload);

                    // 2. 只有明确返回 true（成功或无需重试的业务失败），才进行单条手动 ACK
                    if (shouldAck) {
                        MqAck individualAck = (MqAck) message.getHeaders().get("ACK");
                        if (individualAck != null) {
                            individualAck.acknowledge();
                            log.info(">>>> [ACK-DECISION] topic={} projectId={} decision=ACK reason=SUCCESS_OR_FINAL_FAILURE",
                                    MqTopicConstants.VIDEO_GENERATION_TASK, payload.getProjectId());
                        }
                    } else {
                        // 返回 false 代表发生了可恢复的系统级异常，拒绝 ACK 让其重试或进入死信队列
                        log.warn(">>>> [ACK-DECISION] topic={} projectId={} decision=NACK_RETRY reason=RECOVERABLE_SYSTEM_FAILURE",
                                MqTopicConstants.VIDEO_GENERATION_TASK, payload.getProjectId());
                    }
                } catch (Exception e) {
                    // 兜底防御：防止未捕获的严重系统异常导致静默消费。不执行 ACK，依靠 MQ 机制兜底。
                    log.error(">>>> 处理队列消息发生未知严重异常，拒绝 ACK", e);
                }
            }), mqConsumerExecutor);

            futures.add(future);
        }

        try {
            // 等待批处理任务全部完成，防止主线程过早结束导致异常
            CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
            log.info(">>>> 本批次 {} 条视频生成任务调度完毕", messages.size());
        } catch (Exception e) {
            log.error("等待批处理任务完成时发生异常！", e);
        }
    }

    /**
     * 核心编排：处理单个视频生成任务
     * @return boolean true 代表可以ACK(处理成功/业务异常彻底失败)，false 代表拒绝ACK(系统网络异常需重试)
     */
    private boolean processSingleGenerationTask(VideoGenerationTaskPayload payload) {
        Long projectId = payload.getProjectId();
        RLock lock = redissonClient.getLock(genTaskSupport.lockKey(projectId));
        boolean acquired = false;
        try {
            acquired = lock.tryLock(0, VideoProjectGenTaskSupport.LOCK_LEASE_MINUTES, TimeUnit.MINUTES);
            if (!acquired) {
                log.warn(">>>> 项目 {} 正在被其他流程处理（补偿/MQ），直接ACK由补偿Job处理", projectId);
                return true;
            }
            return doProcessSingleGenerationTask(payload);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn(">>>> 项目 {} 获取分布式锁被中断", projectId);
            return true;
        } finally {
            if (acquired && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private boolean doProcessSingleGenerationTask(VideoGenerationTaskPayload payload) {
        Long projectId = payload.getProjectId();
        Long userId = payload.getUserId();
        String sseId = payload.getSseId();

        try {
            VideoProject videoProject = videoProjectService.getById(projectId);
            applyDuixGenTrace(videoProject, projectId);
            log.info(">>>> 开始处理视频生成任务，{}", BizTraceContext.formatIds(projectId,
                    videoProject != null ? videoProject.getTrainingVideoId() : null));

            if (genTaskSupport.shouldSkipSubmitAndAck(videoProject, projectId)) {
                return true;
            }

            taskQueueService.markProcessing(
                    TaskQueueTypeResolver.resolveVideoProjectTaskType(videoProject.getCreateType()), projectId);

            // 这块调整了AI那边的接口不再使用第三方音色ID，而是直接使用音频URL
//            String thirdpartyVoiceId = videoProject.getThirdpartyVoiceId();
            String resultAudioUrl = videoProject.getResultAudioUrl();
            String modelId = videoProject.getThirdpartyDhId();

            String text = videoProject.getScriptText();

            // 【修复】增加了对音色 ID 和文案的严格判空拦截
            if (StrUtil.isBlank(modelId)) {
                throw BusinessException.error("选择的数字人未完成生成，无第三方数字人ID");
            }
            if (StrUtil.isBlank(resultAudioUrl)) {
                throw BusinessException.error("未选择音色");
            }
            if (StrUtil.isBlank(text)) {
                throw BusinessException.error("视频生成的口播文案不能为空");
            }

            String instruct = StrUtil.blankToDefault(
                    videoProject.getEmotionalTone(), videoProject.getVoiceTone());
            GenerateVideoCommand.GenerateVideoCommandBuilder generateVideoCommandBuilder = GenerateVideoCommand.builder()
                    .modelId(modelId)
                    .referenceAudioUrl(resultAudioUrl)
                    .text(text)
                    .instruct(StrUtil.isNotBlank(instruct) ? instruct : null)
                    .callbackUrl("%s/%s".formatted(callbackUrl,
                            "duix/video-generate-result?sseId=%s&videoProjectId=%s".formatted(
                                    URLEncoder.encode(StrUtil.blankToDefault(sseId, ""), StandardCharsets.UTF_8),
                                    projectId)));
            if (videoProject.getVoiceSpeed() != null) {
                generateVideoCommandBuilder.speed(
                        videoProject.getVoiceSpeed().stripTrailingZeros().toPlainString());
            }
            GenerateVideoCommand command = generateVideoCommandBuilder.build();

            int textLen = StrUtil.isNotBlank(text) ? text.length() : 0;
            log.info(">>>> 常规视频生成请求开始 projectId={}, provider={}, modelId={}, audioUrl={}, textLen={}, speed={}, instructPresent={}, callbackUrl={}",
                    projectId,
                    videoProject.getDhProviderCode(),
                    ScheduleLogUtils.truncate(modelId, 120),
                    ScheduleLogUtils.maskUrl(resultAudioUrl, 200),
                    textLen,
                    (videoProject.getVoiceSpeed() != null ? videoProject.getVoiceSpeed().stripTrailingZeros().toPlainString() : null),
                    StrUtil.isNotBlank(instruct),
                    ScheduleLogUtils.maskUrl(command.getCallbackUrl(), 200));

            long startMs = System.currentTimeMillis();
            IntegrationResult<SubmitTaskResult> videoResp =
                    digitalHumanIntegration.generateVideo(videoProject.getDhProviderCode(), command);
            long costMs = System.currentTimeMillis() - startMs;
            SubmitTaskResult submit = videoResp.requireData("视频任务第三方接口拒绝处理");
            String thirdpartyTaskId = StrUtil.blankToDefault(submit.getTaskCode(), submit.getTaskId());

            log.info(">>>> 常规视频生成请求成功 projectId={}, provider={}, costMs={}, thirdpartyTaskId={}",
                    projectId, videoProject.getDhProviderCode(), costMs, ScheduleLogUtils.truncate(thirdpartyTaskId, 120));

            // 4. 更新数据库状态
            boolean updateRes = videoProjectService.update(new LambdaUpdateWrapper<VideoProject>()
                    .eq(VideoProject::getId, projectId)
                    .in(VideoProject::getStatus, Arrays.asList(0, 3))
                    .and(w -> w.isNull(VideoProject::getThirdpartyTaskId)
                            .or()
                            .eq(VideoProject::getThirdpartyTaskId, ""))
                    .set(VideoProject::getThirdpartyTaskId, thirdpartyTaskId)
            );

            if (!updateRes) {
                log.warn(">>>> 常规视频 projectId={} taskId={} 未写入，未设置 duix-wait 标记，补偿将依赖 updatedAt 兜底",
                        projectId, ScheduleLogUtils.truncate(thirdpartyTaskId, 36));
                return true;
            }
            duixWaitTracker.markWaiting(projectId, thirdpartyTaskId);

            log.info(">>>> 项目 {} 成功提交视频生成任务到 Duix SDK 任务ID {}", projectId, thirdpartyTaskId);
            return true; // 完整成功，ACK 消息

        } catch (BusinessException | DataIntegrityViolationException be) {
            // [处理业务异常]：例如参数错误、第三方明确拒绝等。重试毫无意义，立即落库并结束。
            log.error(">>>> 常规视频生成业务异常 projectId={}, msg={}", projectId, ScheduleLogUtils.truncate(be.getMessage(), 200));
            // 传入 sseId 进行广播通知
            return saveFailedStatusToDB(projectId, userId, sseId, be.getMessage());

        } catch (Exception e) {
            // [处理系统级异常]：如 网络超时(Timeout)、数据库宕机、第三方服务502 等。
            // 此类异常由 VideoProjectStuckCompensationJob 负责补偿重试及超时兜底（含 settle 退点），
            // 因此直接 ACK 释放消息，避免 MQ 补偿与业务补偿重复工作。
            log.error(">>>> 常规视频生成系统异常 projectId={}, msg={}", projectId, ScheduleLogUtils.safeMessage(e, 200), e);
            return true; // 直接 ACK，由业务补偿 Job 负责后续处理
        } finally {
            BizTraceContext.clear();
        }
    }

    private static void applyDuixGenTrace(VideoProject videoProject, Long projectId) {
        if (projectId == null) {
            return;
        }
        BizRootType rootType = BizRootType.VIDEO_PROJECT;
        Long trainingVideoId = null;
        if (videoProject != null) {
            trainingVideoId = videoProject.getTrainingVideoId();
            if (Objects.equals(videoProject.getCreateType(), VideoProjectCreateType.FAST)) {
                rootType = BizRootType.FAST_VIDEO_V2;
            } else if (Objects.equals(videoProject.getCreateType(), VideoProjectCreateType.SALES_CREATIVE)) {
                rootType = BizRootType.SALES_CREATIVE;
            }
        }
        BizTraceContext.set(rootType, projectId, BizStep.DUIX_GEN, trainingVideoId);
    }

    /**
     * 将失败的原因保存到数据库进行兜底，并通过 Redis 发送失败广播以通知前端
     *
     * @return 数据库保存成功则返回 true(可以ACK结束了)，如果数据库也连不上了返回 false(保留 MQ 重试)
     */
    private boolean saveFailedStatusToDB(Long projectId, Long userId, String sseId, String errorMsg) {
        try {
            FailReasonPayload failPayload = FailReasonTranslator.translateSystemReason(
                    errorMsg, FailReasonDomain.VIDEO_PROJECT);
            VideoProject currentProject = videoProjectService.getById(projectId);
            Long notifyUserId = userId;
            if (notifyUserId == null && currentProject != null) {
                notifyUserId = currentProject.getUserId();
            }
            boolean updated = videoProjectService.update(new LambdaUpdateWrapper<VideoProject>()
                    .eq(VideoProject::getId, projectId)
                    .in(VideoProject::getStatus, Arrays.asList(0, 3))
                    .set(VideoProject::getStatus, 2) // 变更为：生成失败
                    .set(VideoProject::getReason, FailReasonCodec.toJson(
                            failPayload.getUserReason(),
                            failPayload.getSystemFailReason()))
            );
            if (!updated) {
                log.warn(">>>> 常规视频作品失败状态未写入（状态可能已变更） projectId={}", projectId);
            } else {
                log.info(">>>> 常规视频作品已标记失败 projectId={}, userReason={}, detail={}",
                        projectId, failPayload.getUserReason(),
                        StrUtil.subPre(failPayload.getSystemFailReason(), 500));
            }
            String taskType = currentProject != null
                    ? TaskQueueTypeResolver.resolveVideoProjectTaskType(currentProject.getCreateType())
                    : TaskQueueTypes.GEN_VIDEO_NORMAL;
            taskQueueService.settle(taskType, projectId, false);

            // 推送失败的 SSE 消息给前端
            if (SseNotifyTargets.canPush(notifyUserId, sseId)) {
                VideoResultNotifyMsg notify = new VideoResultNotifyMsg();
                notify.setStatus(2);
                notify.setReason(failPayload.getUserReason());
                notify.setReasonDetail(failPayload.getSystemFailReason());
                notify.setUserId(notifyUserId);
                notify.setSseId(sseId);
                notify.setTaskId(String.valueOf(projectId));

                redissonClient.getTopic(MqTopicConstants.VIDEO_FAST_GENERATION_RESULT).publish(JSON.toJSONString(notify));
            }
            return true;
        } catch (Exception dbEx) {
            log.error(">>>> 连数据库兜底更新失败状态都发生了异常，必须保留 MQ 消息等待恢复！", dbEx);
            return false;
        }
    }
}