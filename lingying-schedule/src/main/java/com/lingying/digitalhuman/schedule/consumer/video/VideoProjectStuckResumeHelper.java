package com.lingying.digitalhuman.schedule.consumer.video;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.lingying.digitalhuman.common.constant.VideoProjectCreateType;
import com.lingying.digitalhuman.common.enums.TmpFeatureCodeEnum;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.core.entity.AssetTrainingVideo;
import com.lingying.digitalhuman.core.entity.VideoProject;
import com.lingying.digitalhuman.core.json.FailReasonCodec;
import com.lingying.digitalhuman.core.json.FailReasonDomain;
import com.lingying.digitalhuman.core.json.FailReasonTranslator;
import com.lingying.digitalhuman.core.mq.MqProducer;
import com.lingying.digitalhuman.core.mq.msg.FastVideoV2PendingPayload;
import com.lingying.digitalhuman.core.mq.msg.FastVideoV2TrainingDonePayload;
import com.lingying.digitalhuman.core.mq.msg.LicenseTaskPayload;
import com.lingying.digitalhuman.core.mq.msg.VideoGenerationTaskPayload;
import com.lingying.digitalhuman.core.salescreative.SalesCreativePipelineCodec;
import com.lingying.digitalhuman.core.salescreative.SalesCreativePipelineContext;
import com.lingying.digitalhuman.core.support.VideoProjectRetrySupport;
import com.lingying.digitalhuman.integration.digitalhuman.config.DigitalHumanRoutingProperties;
import com.lingying.digitalhuman.schedule.salescreative.SalesCreativeStaleRecovery;
import com.lingying.digitalhuman.schedule.service.IAssetTrainingVideoService;
import com.lingying.digitalhuman.schedule.service.IVideoProjectService;
import com.lingying.digitalhuman.taskqueue.TaskQueueService;
import com.lingying.digitalhuman.taskqueue.TaskQueueTypeResolver;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RAtomicLong;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Objects;

/**
 * 视频作品无 thirdpartyTaskId 卡住时：按路由自动投递 MQ resume（不清字段、不要求失败态）。
 */
@Slf4j
@Component
public class VideoProjectStuckResumeHelper {

    private static final String RESUME_DEBOUNCE_PREFIX = "lingying:video-project:compensate-resume:";
    private static final String RESUME_ATTEMPT_PREFIX = "lingying:video-project:compensate-resume-attempt:";

    @Resource
    private IVideoProjectService videoProjectService;
    @Resource
    private IAssetTrainingVideoService assetTrainingVideoService;
    @Resource
    private MqProducer mqProducer;
    @Resource
    private RedissonClient redissonClient;
    @Resource
    private VideoProjectStuckNotifySupport notifySupport;
    @Resource
    private DigitalHumanRoutingProperties digitalHumanRoutingProperties;
    @Resource
    private TaskQueueService taskQueueService;
    @Value("${integration.digital-human.video-project-resume-debounce-seconds:120}")
    private int videoProjectResumeDebounceSeconds;
    @Value("${sales.creative.stale-processing-minutes:10}")
    private int salesCreativeStaleProcessingMinutes;

    /**
     * @return true 表示已处理（投递 MQ 或标记不可恢复），false 表示跳过（防抖/状态已变）
     */
    public boolean tryResumeWithoutTaskId(VideoProject project) {
        if (!digitalHumanRoutingProperties.isVideoProjectAutoResumeWithoutTaskIdEnabled()) {
            log.info(">>>> 项目 {} 自动补偿（无 taskId）已关闭，等待用户重试", project.getId());
            return false;
        }
        Long projectId = project.getId();
        String debounceKey = RESUME_DEBOUNCE_PREFIX + projectId;
        String attemptKey = RESUME_ATTEMPT_PREFIX + projectId;
        int debounceSeconds = Math.max(30, videoProjectResumeDebounceSeconds);
        if (redissonClient.getBucket(debounceKey).isExists()) {
            log.debug(">>>> 项目 {} 补偿 resume 防抖跳过", projectId);
            return false;
        }

        String topic;
        try {
            if (SalesCreativeStaleRecovery.shouldUseResumeTopic(project, salesCreativeStaleProcessingMinutes)) {
                topic = MqTopicConstants.SALES_CREATIVE_RESUME_TASK;
                log.info(">>>> 项目 {} 销售创作 PROCESSING 超时，补偿投递 resume 队列", projectId);
            } else {
                topic = VideoProjectRetrySupport.resolveTopic(project, VideoProjectRetrySupport.MODE_AUTO);
            }
        } catch (BusinessException e) {
            log.warn(">>>> 项目 {} 补偿 resume 无法解析 topic: {}", projectId, e.getMessage());
            markUnrecoverable(project, e.getMessage(), resolveSseId(project));
            return true;
        }

        log.info(">>>> 项目 {} 补偿 resume 解析 topic={}, createType={}", projectId, topic, project.getCreateType());

        if (Objects.equals(topic, MqTopicConstants.VIDEO_GENERATION_TASK)) {
            if (shouldHoldForManualRetry(topic, project)) {
                log.warn(">>>> 项目 {} 补偿 resume 缺少 thirdpartyDhId/resultAudioUrl，等待用户重试或后续补偿",
                        projectId);
                if (digitalHumanRoutingProperties.isVideoProjectFailWhenResumePrerequisitesMissing()) {
                    markUnrecoverable(project, "作品缺少模型或音频信息，请手动重试", resolveSseId(project));
                    return true;
                }
                return false;
            }
        }

        int maxAttempts = Math.max(1, digitalHumanRoutingProperties.getVideoProjectAutoResumeWithoutTaskIdMaxAttempts());
        RAtomicLong counter = redissonClient.getAtomicLong(attemptKey);
        long attempts = counter.incrementAndGet();
        counter.expire(Duration.ofDays(1));
        log.info(">>>> 项目 {} 补偿 resume 尝试计数 {}/{}", projectId, attempts, maxAttempts);
        if (shouldStopAutoResume(attempts, maxAttempts)) {
            log.warn(">>>> 项目 {} 自动补偿（无 taskId）已达上限 {}/{}，转用户重试", projectId, attempts, maxAttempts);
            if (digitalHumanRoutingProperties.isVideoProjectFailWhenResumePrerequisitesMissing()) {
                markUnrecoverable(project, "自动补偿次数已达上限，请手动重试", resolveSseId(project));
            }
            return true;
        }

        // 重试时重新预扣点数：已退款则重新预扣，未结算则沿用之前的预扣
        try {
            String retryTaskType = TaskQueueTypeResolver.resolveVideoProjectTaskType(project.getCreateType());
            String retryFeatureCode = switch (project.getCreateType()) {
                case VideoProjectCreateType.FAST -> TmpFeatureCodeEnum.GEN_VIDEO_FAST_CODE;
                case VideoProjectCreateType.SALES_CREATIVE -> TmpFeatureCodeEnum.COMPOSE_VIDEO_CODE;
                default -> TmpFeatureCodeEnum.GEN_VIDEO_NORMAL_CODE;
            };
            taskQueueService.rechargeForRetry(project.getUserId(), retryTaskType, projectId, 1, retryFeatureCode);
        } catch (BusinessException e) {
            log.warn(">>>> 项目 {} 补偿 resume 重试预扣失败: {}", projectId, e.getMessage());
            return false;
        }

        try {
            dispatchMq(project, topic);
            boolean touched = videoProjectService.update(new LambdaUpdateWrapper<VideoProject>()
                    .eq(VideoProject::getId, projectId)
                    .in(VideoProject::getStatus, Arrays.asList(0, 3))
                    .set(VideoProject::getUpdatedAt, LocalDateTime.now()));
            if (!touched) {
                log.warn(">>>> 项目 {} 补偿 resume MQ 已投递但状态已变更", projectId);
                return false;
            }
            // 不删除计数器，让它累积，超过 maxAttempts 后会触发 markUnrecoverable
            redissonClient.getBucket(debounceKey).set("1", Duration.ofSeconds(debounceSeconds));
            log.info(">>>> 项目 {} 补偿 resume 已投递 topic={}", projectId, topic);
            return true;
        } catch (Exception e) {
            log.error(">>>> 项目 {} 补偿 resume 投递 MQ 失败", projectId, e);
            return false;
        }
    }

    public String resolveSseId(VideoProject project) {
        if (project == null) {
            return null;
        }
        if (Objects.equals(project.getCreateType(), VideoProjectCreateType.SALES_CREATIVE)) {
            SalesCreativePipelineContext ctx = SalesCreativePipelineCodec.parse(project.getPipelineContext());
            if (StrUtil.isNotBlank(ctx.getSseId())) {
                return ctx.getSseId();
            }
        }
        if (project.getTrainingVideoId() == null) {
            return null;
        }
        try {
            String raw = redissonClient.<String>getBucket(
                    MqTopicConstants.redisFastVideoV2PendingKey(project.getTrainingVideoId())).get();
            if (StrUtil.isBlank(raw)) {
                return null;
            }
            FastVideoV2PendingPayload pending = JSON.parseObject(raw, FastVideoV2PendingPayload.class);
            return pending != null ? pending.getSseId() : null;
        } catch (Exception e) {
            log.debug(">>>> 项目 {} 解析 pending sseId 失败", project.getId(), e);
            return null;
        }
    }

    private void dispatchMq(VideoProject project, String topic) throws Exception {
        Long userId = project.getUserId();
        String sseId = resolveSseId(project);
        log.info(">>>> 项目 {} 补偿 dispatchMq：topic={}, userId={}, sseId={}",
                project.getId(), topic, userId, sseId);
        if (Objects.equals(topic, MqTopicConstants.FAST_VIDEO_V2_PENDING_REGISTER_TASK)) {
            Long trainingVideoId = project.getTrainingVideoId();
            if (trainingVideoId == null) {
                throw BusinessException.error("作品未关联训练视频");
            }
            AssetTrainingVideo tv = assetTrainingVideoService.queryByIdAny(trainingVideoId);

            FastVideoV2PendingPayload pending = new FastVideoV2PendingPayload();
            pending.setTrainingVideoId(trainingVideoId);
            pending.setProjectId(project.getId());
            pending.setUserId(userId);
            pending.setSseId(sseId);
            pending.setOverrideVoiceId(null);
            mqProducer.send(topic, JSON.toJSONString(pending));
            log.info(">>>> 项目 {} 补偿已发送 FAST_VIDEO_V2_PENDING_REGISTER_TASK, trainingVideoId={}", project.getId(), trainingVideoId);

            boolean trainingReady = tv != null
                    && Objects.equals(tv.getTrainingStatus(), 1)
                    && StrUtil.isNotBlank(tv.getThirdpartyId());
            if (trainingReady) {
                FastVideoV2TrainingDonePayload done = new FastVideoV2TrainingDonePayload();
                done.setTrainingVideoId(trainingVideoId);
                done.setSuccess(true);
                mqProducer.send(MqTopicConstants.FAST_VIDEO_V2_TRAINING_DONE_TASK, JSON.toJSONString(done));
                log.info(">>>> 项目 {} 补偿已发送 FAST_VIDEO_V2_TRAINING_DONE_TASK, trainingVideoId={}", project.getId(), trainingVideoId);
            } else {
                LicenseTaskPayload trainPayload = new LicenseTaskPayload();
                trainPayload.setTaskId(String.valueOf(trainingVideoId));
                trainPayload.setVideoId(trainingVideoId);
                trainPayload.setNeedNotify(false);
                trainPayload.setSseId(sseId);
                mqProducer.send(MqTopicConstants.TRAINING_VIDEO_TASK, JSON.toJSONString(trainPayload));
                log.info(">>>> 项目 {} 补偿已发送 TRAINING_VIDEO_TASK, trainingVideoId={}", project.getId(), trainingVideoId);
            }
            return;
        }

        VideoGenerationTaskPayload payload = new VideoGenerationTaskPayload();
        payload.setSseId(sseId);
        payload.setProjectId(project.getId());
        payload.setUserId(userId);
        mqProducer.send(topic, JSON.toJSONString(payload));
        log.info(">>>> 项目 {} 补偿已发送 topic={}, payload.projectId={}", project.getId(), topic, payload.getProjectId());
    }

    static boolean shouldHoldForManualRetry(String topic, VideoProject project) {
        if (!Objects.equals(topic, MqTopicConstants.VIDEO_GENERATION_TASK)) {
            return false;
        }
        return project == null
                || StrUtil.isBlank(project.getThirdpartyDhId())
                || StrUtil.isBlank(project.getResultAudioUrl());
    }

    static boolean shouldStopAutoResume(long attempts, int maxAttempts) {
        return attempts > Math.max(1, maxAttempts);
    }

    private void markUnrecoverable(VideoProject project, String systemReason, String sseId) {
        var failPayload = FailReasonTranslator.translateSystemReason(systemReason, FailReasonDomain.VIDEO_PROJECT);
        log.warn(">>>> 项目 {} 补偿已达上限，标记为不可恢复: userReason={}, detail={}",
                project.getId(), failPayload.getUserReason(),
                StrUtil.subPre(failPayload.getSystemFailReason(), 500));
        videoProjectService.update(new LambdaUpdateWrapper<VideoProject>()
                .eq(VideoProject::getId, project.getId())
                .in(VideoProject::getStatus, Arrays.asList(0, 3))
                .set(VideoProject::getStatus, 2)
                .set(VideoProject::getReason, FailReasonCodec.toJson(
                        failPayload.getUserReason(), failPayload.getSystemFailReason())));
        notifySupport.publishFailure(project.getId(), project.getUserId(), sseId, failPayload);
        try {
            String taskType = TaskQueueTypeResolver.resolveVideoProjectTaskType(project.getCreateType());
            taskQueueService.settle(taskType, project.getId(), false);
        } catch (Exception e) {
            log.warn(">>>> 项目 {} markUnrecoverable settle task_queue 异常", project.getId(), e);
        }
    }
}
