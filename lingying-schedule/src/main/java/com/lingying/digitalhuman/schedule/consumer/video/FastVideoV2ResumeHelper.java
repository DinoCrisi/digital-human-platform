package com.lingying.digitalhuman.schedule.consumer.video;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.common.constant.FastVideoTrainingType;
import com.lingying.digitalhuman.common.enums.VideoProjectStatus;
import com.lingying.digitalhuman.core.entity.AssetTrainingVideo;
import com.lingying.digitalhuman.core.entity.AssetVoice;
import com.lingying.digitalhuman.core.entity.VideoProject;
import com.lingying.digitalhuman.core.json.FailReasonCodec;
import com.lingying.digitalhuman.core.json.FailReasonDomain;
import com.lingying.digitalhuman.core.json.FailReasonPayload;
import com.lingying.digitalhuman.core.json.FailReasonTranslator;
import com.lingying.digitalhuman.core.mq.MqProducer;
import com.lingying.digitalhuman.common.sse.SseNotifyTargets;
import com.lingying.digitalhuman.core.mq.msg.FastVideoV2PendingPayload;
import com.lingying.digitalhuman.core.mq.msg.VideoGenerationTaskPayload;
import com.lingying.digitalhuman.core.mq.msg.VideoResultNotifyMsg;
import com.lingying.digitalhuman.schedule.service.IAssetTrainingVideoService;
import com.lingying.digitalhuman.schedule.service.IAssetVoiceService;
import com.lingying.digitalhuman.schedule.service.IVideoProjectService;
import com.lingying.digitalhuman.taskqueue.TaskQueueService;
import com.lingying.digitalhuman.taskqueue.TaskQueueTypes;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Objects;

/**
 * 快速创作 v2：训练完成后由 {@link FastVideoV2TrainingDoneConsumer} 调用，从 Redis 读取待恢复上下文，
 * 补全作品第三方 ID 并通过 {@link com.lingying.digitalhuman.core.mq.MqProducer} 投递「常规」视频生成任务。
 */
@Slf4j
@Component
public class FastVideoV2ResumeHelper {

    @Resource
    private RedissonClient redissonClient;
    @Resource
    private IVideoProjectService videoProjectService;
    @Resource
    private IAssetTrainingVideoService assetTrainingVideoService;
    @Resource
    private IAssetVoiceService assetVoiceService;
    @Resource
    private MqProducer mqProducer;
    @Resource
    private TaskQueueService taskQueueService;

    public void onTrainingSuccess(Long trainingVideoId) {
        String key = MqTopicConstants.redisFastVideoV2PendingKey(trainingVideoId);
        String raw = redissonClient.<String>getBucket(key).getAndDelete();
        if (StrUtil.isBlank(raw)) {
            log.warn(">>>> FastVideoV2 续跑跳过：Redis 无待恢复上下文 trainingVideoId={}, key={}", trainingVideoId, key);
            return;
        }
        FastVideoV2PendingPayload p;
        try {
            p = JSON.parseObject(raw, FastVideoV2PendingPayload.class);
        } catch (Exception e) {
            log.warn(">>>> FastVideoV2 待恢复数据解析失败 key={}", key, e);
            return;
        }
        if (p.getProjectId() == null || p.getUserId() == null) {
            log.warn(">>>> FastVideoV2 待恢复数据缺少 projectId/userId trainingVideoId={}", trainingVideoId);
            return;
        }
        log.info(">>>> FastVideoV2 续跑开始 trainingVideoId={}, projectId={}", trainingVideoId, p.getProjectId());

        VideoProject project = videoProjectService.getById(p.getProjectId());
        if (project == null || !Objects.equals(project.getUserId(), p.getUserId())) {
            log.warn(">>>> FastVideoV2 作品不存在或用户不匹配 projectId={}", p.getProjectId());
            return;
        }
        if (!Objects.equals(project.getStatus(), VideoProjectStatus.QUEUED.getCode())) {
            log.warn(">>>> FastVideoV2 作品状态非排队，跳过恢复 projectId={}, status={}", p.getProjectId(), project.getStatus());
            return;
        }

        AssetTrainingVideo video = assetTrainingVideoService.queryByIdAny(trainingVideoId);
        if (video == null || StrUtil.isBlank(video.getThirdpartyId())
                || video.getTrainingStatus() == null || video.getTrainingStatus() != 1) {
            log.warn(">>>> FastVideoV2 续跑失败：训练视频未就绪 projectId={}, trainingVideoId={}, videoExists={}, "
                            + "trainingStatus={}, thirdpartyIdPresent={}",
                    p.getProjectId(), trainingVideoId, video != null,
                    video != null ? video.getTrainingStatus() : null,
                    video != null && StrUtil.isNotBlank(video.getThirdpartyId()));
            markProjectFailed(p.getProjectId(), p.getSseId(), "训练视频未就绪，无法生成作品");
            return;
        }

        boolean overrideFromUser = p.getOverrideVoiceId() != null && p.getOverrideVoiceId() > 0
                && !Objects.equals(p.getOverrideVoiceId(), FastVideoTrainingType.PLACEHOLDER_VOICE_ID);
        Long effectiveVoiceId = overrideFromUser ? p.getOverrideVoiceId() : video.getVoiceId();

        if (effectiveVoiceId == null) {
            log.warn(">>>> FastVideoV2 续跑失败：无有效音色 projectId={}, trainingVideoId={}, overrideVoiceId={}, videoVoiceId={}",
                    p.getProjectId(), trainingVideoId, p.getOverrideVoiceId(), video.getVoiceId());
            markProjectFailed(p.getProjectId(), p.getSseId(), "训练视频未绑定音色，无法生成作品");
            return;
        }

        AssetVoice voice = assetVoiceService.queryByIdAny(effectiveVoiceId);
        // 快速创作 v2 新上传且未保存素材时，训练会生成 isTmp=1 的「原声」音色，应允许用于合成
        boolean trainingDerivedVoice = !overrideFromUser
                || Objects.equals(effectiveVoiceId, video.getVoiceId());
        if (voice == null) {
            log.warn(">>>> FastVideoV2 音色不存在 effectiveVoiceId={}, trainingVideoId={}, overrideFromUser={}",
                    effectiveVoiceId, trainingVideoId, overrideFromUser);
            markProjectFailed(p.getProjectId(), p.getSseId(), "音色不存在或已删除");
            return;
        }
        if (!trainingDerivedVoice && Objects.equals(voice.getIsTmp(), 1)) {
            log.warn(">>>> FastVideoV2 用户指定音色为临时素材不可用 voiceId={}, trainingVideoId={}",
                    effectiveVoiceId, trainingVideoId);
            markProjectFailed(p.getProjectId(), p.getSseId(), "音色不存在或已删除");
            return;
        }
        if (StrUtil.isBlank(voice.getAudioUrl())) {
            log.warn(">>>> FastVideoV2 续跑失败：音色无音频 projectId={}, voiceId={}", p.getProjectId(), effectiveVoiceId);
            markProjectFailed(p.getProjectId(), p.getSseId(), "音色缺少音频地址，无法生成作品");
            return;
        }
        if (!Objects.equals(voice.getUserId(), project.getUserId())
                && !(voice.getIsPublic() != null && voice.getIsPublic() == 1)) {
            log.warn(">>>> FastVideoV2 续跑失败：音色权限 projectId={}, voiceId={}, voiceUserId={}, projectUserId={}",
                    p.getProjectId(), effectiveVoiceId, voice.getUserId(), project.getUserId());
            markProjectFailed(p.getProjectId(), p.getSseId(), "无权使用所选音色");
            return;
        }

        boolean updated = videoProjectService.update(new LambdaUpdateWrapper<VideoProject>()
                .eq(VideoProject::getId, project.getId())
                .eq(VideoProject::getStatus, VideoProjectStatus.QUEUED.getCode())
                .set(VideoProject::getTrainingVideoId, video.getId())
                .set(VideoProject::getThirdpartyDhId, video.getThirdpartyId())
                .set(VideoProject::getVoiceId, voice.getId())
                .set(VideoProject::getResultAudioUrl, voice.getAudioUrl())
        );
        if (!updated) {
            log.warn(">>>> FastVideoV2 补全作品信息失败（乐观锁或状态已变） projectId={}", project.getId());
            return;
        }

        VideoGenerationTaskPayload mqPayload = new VideoGenerationTaskPayload();
        mqPayload.setSseId(p.getSseId());
        mqPayload.setProjectId(project.getId());
        mqPayload.setUserId(project.getUserId());
        try {
            mqProducer.send(MqTopicConstants.VIDEO_GENERATION_TASK, JSON.toJSONString(mqPayload));
            log.info(">>>> FastVideoV2 训练完成，已投递常规视频生成 trainingVideoId={}, projectId={}",
                    trainingVideoId, project.getId());
        } catch (Exception ex) {
            log.error(">>>> FastVideoV2 训练完成但投递视频生成 MQ 失败 projectId={}", project.getId(), ex);
            markProjectFailed(p.getProjectId(), p.getSseId(), "系统繁忙，视频生成任务投递失败，请稍后重试");
        }
    }

    public void onTrainingFailure(Long trainingVideoId, CharSequence reason) {
        String key = MqTopicConstants.redisFastVideoV2PendingKey(trainingVideoId);
        String raw = redissonClient.<String>getBucket(key).getAndDelete();
        if (StrUtil.isBlank(raw)) {
            log.warn(">>>> FastVideoV2 训练失败但 Redis 无 pending 上下文，无法关联作品 trainingVideoId={}, reason={}",
                    trainingVideoId, StrUtil.subPre(StrUtil.toStringOrNull(reason), 200));
            return;
        }
        FastVideoV2PendingPayload p;
        try {
            p = JSON.parseObject(raw, FastVideoV2PendingPayload.class);
        } catch (Exception e) {
            log.warn(">>>> FastVideoV2 训练失败待恢复数据解析失败 trainingVideoId={}", trainingVideoId, e);
            return;
        }
        if (p.getProjectId() == null) {
            log.warn(">>>> FastVideoV2 训练失败待恢复数据缺少 projectId trainingVideoId={}", trainingVideoId);
            return;
        }
        String msg = reason != null ? reason.toString() : "训练失败";
        log.warn(">>>> FastVideoV2 训练失败，标记关联作品失败 projectId={}, trainingVideoId={}, reason={}",
                p.getProjectId(), trainingVideoId, StrUtil.subPre(msg, 200));
        markProjectFailed(p.getProjectId(), p.getSseId(), "训练视频失败：" + StrUtil.subPre(msg, 500));
    }

    private void markProjectFailed(Long projectId, String sseId, String reason) {
        log.warn(">>>> FastVideoV2 作品落库失败 projectId={}, sseId={}, reason={}", projectId, sseId, reason);
        FailReasonPayload failPayload = FailReasonTranslator.translateSystemReason(
                reason, FailReasonDomain.VIDEO_PROJECT);
        try {
            boolean updated = videoProjectService.update(new LambdaUpdateWrapper<VideoProject>()
                    .eq(VideoProject::getId, projectId)
                    .in(VideoProject::getStatus, Arrays.asList(0, 3))
                    .set(VideoProject::getStatus, VideoProjectStatus.FAILURE.getCode())
                    .set(VideoProject::getReason, FailReasonCodec.toJson(
                            failPayload.getUserReason(),
                            failPayload.getSystemFailReason()))
            );
            if (!updated) {
                log.warn(">>>> FastVideoV2 作品失败状态未写入（状态可能已非排队/生成中） projectId={}", projectId);
            } else {
                log.info(">>>> FastVideoV2 作品已标记失败 projectId={}, userReason={}",
                        projectId, failPayload.getUserReason());
            }
        } catch (Exception e) {
            log.error(">>>> FastVideoV2 标记作品失败落库异常 projectId={}", projectId, e);
        }
        settleTaskQueue(projectId, false);
        Long notifyUserId = resolveProjectUserId(projectId);
        if (SseNotifyTargets.canPush(notifyUserId, sseId)) {
            try {
                VideoResultNotifyMsg notify = new VideoResultNotifyMsg();
                notify.setStatus(2);
                notify.setReason(failPayload.getUserReason());
                notify.setReasonDetail(failPayload.getSystemFailReason());
                notify.setUserId(notifyUserId);
                notify.setSseId(sseId);
                notify.setTaskId(String.valueOf(projectId));
                redissonClient.getTopic(MqTopicConstants.VIDEO_FAST_GENERATION_RESULT).publish(JSON.toJSONString(notify));
            } catch (Exception e) {
                log.warn(">>>> FastVideoV2 失败广播异常 projectId={}", projectId, e);
            }
        }
    }

    /**
     * 结算任务队列：将预扣状态更新为退款/失败，并返回预扣资源。
     * settle 内部有 CAS 幂等判断（仅当 point_settled=PRE_DEDUCTED 时才执行），多次调用安全。
     */
    private void settleTaskQueue(Long projectId, boolean success) {
        if (projectId == null) {
            return;
        }
        try {
            taskQueueService.settle(TaskQueueTypes.GEN_VIDEO_FAST, projectId, success);
        } catch (Exception e) {
            log.warn(">>>> FastVideoV2 task_queue settle 异常 projectId={}", projectId, e);
        }
    }

    private Long resolveProjectUserId(Long projectId) {
        if (projectId == null) {
            return null;
        }
        VideoProject project = videoProjectService.getById(projectId);
        return project != null ? project.getUserId() : null;
    }
}
