package com.lingying.digitalhuman.web.service;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.lingying.digitalhuman.common.constant.VideoProjectCreateType;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.common.sse.SseSessionIds;
import com.lingying.digitalhuman.core.callback.AudioCallback;
import com.lingying.digitalhuman.core.callback.VideoCallback;
import com.lingying.digitalhuman.core.entity.AssetTrainingVideo;
import com.lingying.digitalhuman.core.entity.AssetVoice;
import com.lingying.digitalhuman.core.entity.AudioSynthesis;
import com.lingying.digitalhuman.core.entity.VideoProject;
import com.lingying.digitalhuman.core.json.FailReasonCodec;
import com.lingying.digitalhuman.core.json.FailReasonDomain;
import com.lingying.digitalhuman.core.json.FailReasonPayload;
import com.lingying.digitalhuman.core.json.FailReasonTranslator;
import com.lingying.digitalhuman.core.mq.MqProducer;
import com.lingying.digitalhuman.core.mq.msg.AudioResultNotify;
import com.lingying.digitalhuman.core.mq.msg.SalesCreativeVideoTaskPayload;
import com.lingying.digitalhuman.core.mq.msg.VideoResultNotifyMsg;
import com.lingying.digitalhuman.core.salescreative.SalesCreativeConstants;
import com.lingying.digitalhuman.core.salescreative.SalesCreativePipelineCodec;
import com.lingying.digitalhuman.core.salescreative.SalesCreativePipelineContext;
import com.lingying.digitalhuman.integration.enums.DuixTaskStatus;
import com.lingying.digitalhuman.core.util.VideoProjectTimeDisplay;
import com.lingying.digitalhuman.taskqueue.TaskQueueService;
import com.lingying.digitalhuman.taskqueue.TaskQueueTypeResolver;
import com.lingying.digitalhuman.taskqueue.TaskQueueTypes;
import com.lingying.digitalhuman.integration.utils.VideoEstimationUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RedissonClient;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Objects;

/**
 * duix回调服务
 *
 * @since: 2026/5/7
 */
@Slf4j
@Service
public class DuixCallbackService {

    @Resource
    private RedissonClient redissonClient; // 替换原来的 SseSessionManager
    @Resource
    private IAssetVoiceService assetVoiceService;
    @Resource
    private IAssetTrainingVideoService trainingVideoService;
    @Resource
    private IVideoProjectService videoProjectService;
    @Resource
    private IAudioSynthesisService audioSynthesisService;
    @Resource
    private MqProducer mqProducer;
    @Resource
    private TaskQueueService taskQueueService;

    private final DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Async
    public void audioGenerateResult(AudioCallback callback) {
        String synthesisId = callback.getSynthesisId();
        String sseId = callback.getSseId();
        log.info(">>> [音频回调] 收到回调请求. synthesisId: {}, sseId: {}, callback: {}",
                synthesisId, sseId, JSON.toJSONString(callback));

        AudioSynthesis audioSynthesis = audioSynthesisService.getById(synthesisId);
        if (audioSynthesis == null) {
            log.warn("[音频回调] 音频作品不存在, 本次回调不处理. synthesisId: {}", synthesisId);
            return;
        }
        warnIfCallbackSseIdUserMismatch(sseId, audioSynthesis.getUserId(), "音频回调");

        if (audioSynthesis.getStatus() == 1 || audioSynthesis.getStatus() == 2) {
            log.info("[音频回调] 音频作品已是终态, 忽略重复回调. synthesisId: {}, 当前状态: {}", synthesisId, audioSynthesis.getStatus());
            return;
        }

        DuixTaskStatus status = resolveAudioCallbackStatus(callback.getStatus());
        if (status == null) {
            return;
        }

        boolean isSuccess = status == DuixTaskStatus.AUDIO_COMPLETED;
        String audioUrl = callback.getAudioUrl();
        String duration = callback.getDuration();
        log.info(">>> [音频回调] 任务解析结果: synthesisId: {}, 是否成功: {}", synthesisId, isSuccess);

        // 1. 更新数据库
        boolean dbUpdated = audioSynthesisService.update(new LambdaUpdateWrapper<AudioSynthesis>()
                .set(AudioSynthesis::getStatus, isSuccess ? 1 : 2)
                .set(isSuccess, AudioSynthesis::getResultAudioUrl, audioUrl)
                .set(isSuccess, AudioSynthesis::getDuration, duration)
                .eq(AudioSynthesis::getStatus, 0)
                .eq(AudioSynthesis::getId, synthesisId)
        );

        // 2. 数据库更新成功后，通过 Redis 广播通知所有服务器实例推送 SSE
        if (dbUpdated) {
            AudioResultNotify notify = new AudioResultNotify();
            notify.setTaskId(synthesisId);
            notify.setUserId(audioSynthesis.getUserId());
            notify.setStatus(isSuccess ? 1 : 2);
            notify.setResultAudioUrl(audioUrl);

            if (isSuccess && StrUtil.isNotBlank(duration)) {
                try {
                    notify.setDuration(Double.valueOf(duration).intValue());
                } catch (NumberFormatException e) {
                    log.warn("[音频回调] 时长解析异常: {}", duration);
                }
            }

            // 发送 Redis 广播
            redissonClient.getTopic(MqTopicConstants.AUDIO_SYNTHESIS_RESULT).publish(JSON.toJSONString(notify));
            log.info(">>> [音频回调] 任务处理完成，已发送Redis广播通知. synthesisId: {}", synthesisId);
        } else {
            log.warn(">>> [音频回调] 任务处理完成，但数据库未实际更新(可能已被其他线程修改). synthesisId: {}", synthesisId);
        }
    }

    @Async
    public void videoGenerateResult(VideoCallback callback) {
        String videoProjectId = callback.getVideoId();
        String sseId = callback.getSseId();
        String duration = callback.getDuration();
        log.info(">>> [视频回调] 收到回调请求. videoProjectId: {}, callback: {}",
                videoProjectId, JSON.toJSONString(callback));

        VideoProject projectInfo = videoProjectService.getById(videoProjectId);
        if (projectInfo == null) {
            log.warn("[视频回调] 视频作品不存在, 本次回调不处理. videoProjectId: {}", videoProjectId);
            return;
        }
        warnIfCallbackSseIdUserMismatch(sseId, projectInfo.getUserId(), "视频回调");

        if (projectInfo.getStatus() == 1 || projectInfo.getStatus() == 2) {
            log.info("[视频回调] 视频作品已是终态, 忽略重复回调. videoProjectId: {}, 当前状态: {}", videoProjectId, projectInfo.getStatus());
            return;
        }

        if (Objects.equals(projectInfo.getCreateType(), VideoProjectCreateType.SALES_CREATIVE)) {
            handleSalesCreativeVideoCallback(projectInfo, callback, sseId, duration);
            return;
        }

        DuixTaskStatus status = resolveVideoCallbackStatus(callback.getStatus());
        if (status == null) {
            return;
        }

        Integer durationInt = null;
        Long generatorTotalTime = null;
        if (StrUtil.isNotBlank(callback.getDuration())) {
            try {
                durationInt = Double.valueOf(callback.getDuration()).intValue();
                generatorTotalTime = VideoEstimationUtils.estimateGenerationTime(durationInt);
            } catch (NumberFormatException e) {
                log.warn("[视频回调] 视频时长解析异常: {}", callback.getDuration());
            }
        } else {
            generatorTotalTime = projectInfo.getGeneratorTotalTime();
        }
        if (status == DuixTaskStatus.VIDEO_PROCESSING) {
            generatorTotalTime = VideoProjectTimeDisplay.resolveGeneratorTotalSeconds(generatorTotalTime);
        }

        boolean dbUpdated = false;
        LocalDateTime startTime = LocalDateTime.now();
        LambdaUpdateWrapper<VideoProject> updateWrapper = new LambdaUpdateWrapper<VideoProject>()
                .eq(VideoProject::getId, videoProjectId);

        if (status == DuixTaskStatus.VIDEO_PROCESSING) {
            updateWrapper.eq(VideoProject::getStatus, 3) // 仅当排队中时才更新为生成中
                    .set(VideoProject::getStatus, 0)
                    .set(VideoProject::getGeneratorStartTime, startTime)
                    .set(durationInt != null, VideoProject::getDuration, durationInt)
                    .set(VideoProject::getGeneratorTotalTime, generatorTotalTime);
            dbUpdated = videoProjectService.update(updateWrapper);
        } else if (status == DuixTaskStatus.VIDEO_COMPLETED) {
            updateWrapper.in(VideoProject::getStatus, Arrays.asList(0, 3))
                    .set(VideoProject::getStatus, 1)
                    .set(StrUtil.isNotBlank(callback.getMessage()), VideoProject::getReason, callback.getMessage())
                    .set(durationInt != null, VideoProject::getDuration, durationInt)
                    .set(StrUtil.isNotBlank(callback.getResolution()), VideoProject::getResolution, callback.getResolution())
                    .set(StrUtil.isNotBlank(callback.getVideoUrl()), VideoProject::getVideoUrl, callback.getVideoUrl());
            dbUpdated = videoProjectService.update(updateWrapper);
            settleVideoProject(videoProjectId, true);
        } else if (status == DuixTaskStatus.VIDEO_FAILED || status == DuixTaskStatus.AUDIO_FAILED) {
            String systemFailReason = StrUtil.blankToDefault(callback.getMessage(),
                    status == DuixTaskStatus.AUDIO_FAILED ? "音频合成失败" : "视频合成失败");
            FailReasonPayload failPayload = FailReasonTranslator.translateSystemReason(
                    systemFailReason, FailReasonDomain.VIDEO_PROJECT);
            updateWrapper.in(VideoProject::getStatus, Arrays.asList(0, 3))
                    .set(VideoProject::getStatus, 2)
                    .set(VideoProject::getReason, FailReasonCodec.toJson(
                            failPayload.getUserReason(),
                            failPayload.getSystemFailReason()));
            dbUpdated = videoProjectService.update(updateWrapper);
        }

        if (dbUpdated) {
            if (status == DuixTaskStatus.VIDEO_PROCESSING) {
                markTaskQueueProcessing(videoProjectId);
            } else if (status == DuixTaskStatus.VIDEO_COMPLETED) {
                cleanupTmpAssetsAfterVideoSuccess(projectInfo);
            } else if (status == DuixTaskStatus.VIDEO_FAILED || status == DuixTaskStatus.AUDIO_FAILED) {
                settleVideoProject(videoProjectId, false);
            }
            VideoResultNotifyMsg notify = new VideoResultNotifyMsg();
            notify.setTaskId(videoProjectId);
            notify.setUserId(projectInfo.getUserId());
            notify.setStatus(status.getBizStatus());
            notify.setDuration(duration);
            notify.setVideoUrl(callback.getVideoUrl());
            if (status == DuixTaskStatus.VIDEO_FAILED || status == DuixTaskStatus.AUDIO_FAILED) {
                FailReasonPayload failPayload = FailReasonTranslator.translateSystemReason(
                        callback.getMessage(), FailReasonDomain.VIDEO_PROJECT);
                notify.setReason(failPayload.getUserReason());
                notify.setReasonDetail(failPayload.getSystemFailReason());
            } else {
                notify.setReason(callback.getMessage());
            }
            if (status == DuixTaskStatus.VIDEO_PROCESSING) {
                notify.setGeneratorTotalTime(generatorTotalTime);
                notify.setGeneratorStartTime(formatter.format(startTime));
            }

            redissonClient.getTopic(MqTopicConstants.VIDEO_FAST_GENERATION_RESULT).publish(JSON.toJSONString(notify));
            log.info(">>> [视频回调] 已发送Redis广播通知. videoProjectId: {}, duixStatus={}", videoProjectId,
                    status.getDuixTaskStatus());
        }
    }

    /**
     * 销售创作台：口播 Duix 回调仅标记中间态，终态在 schedule 合成完成后推送。
     */
    private void handleSalesCreativeVideoCallback(VideoProject project, VideoCallback callback,
                                                  String sseId, String duration) {
        DuixTaskStatus status = resolveVideoCallbackStatus(callback.getStatus());
        if (status == null) {
            return;
        }
        Long projectId = project.getId();
        Long ownerUserId = project.getUserId();
        warnIfCallbackSseIdUserMismatch(sseId, ownerUserId, "销售创作视频回调");
        SalesCreativePipelineContext ctx = SalesCreativePipelineCodec.parse(project.getPipelineContext());
        String pipelineSseId = ctx.getSseId();

        if (status == DuixTaskStatus.VIDEO_PROCESSING) {
            videoProjectService.update(new LambdaUpdateWrapper<VideoProject>()
                    .eq(VideoProject::getId, projectId)
                    .in(VideoProject::getStatus, Arrays.asList(3, 0))
                    .set(VideoProject::getStatus, 0));
            if (ownerUserId != null) {
                VideoResultNotifyMsg notify = new VideoResultNotifyMsg();
                notify.setTaskId(String.valueOf(projectId));
                notify.setUserId(ownerUserId);
                notify.setStatus(0);
                notify.setReason("口播视频生成中");
                enrichSalesCreativeGeneratorTiming(notify, project);
                redissonClient.getTopic(MqTopicConstants.VIDEO_FAST_GENERATION_RESULT)
                        .publish(JSON.toJSONString(notify));
            }
            return;
        }

        if (status == DuixTaskStatus.VIDEO_FAILED || status == DuixTaskStatus.AUDIO_FAILED) {
            FailReasonPayload failPayload = FailReasonTranslator.translateSystemReason(
                    callback.getMessage(), FailReasonDomain.VIDEO_PROJECT);
            ctx.setStage(SalesCreativePipelineContext.STAGE_FAILED);
            videoProjectService.update(new LambdaUpdateWrapper<VideoProject>()
                    .eq(VideoProject::getId, projectId)
                    .in(VideoProject::getStatus, Arrays.asList(0, 3))
                    .set(VideoProject::getStatus, 2)
                    .set(VideoProject::getReason, FailReasonCodec.toJson(
                            failPayload.getUserReason(), failPayload.getSystemFailReason()))
                    .set(VideoProject::getPipelineContext, SalesCreativePipelineCodec.toJson(ctx)));
            if (ownerUserId != null) {
                VideoResultNotifyMsg notify = new VideoResultNotifyMsg();
                notify.setTaskId(String.valueOf(projectId));
                notify.setUserId(ownerUserId);
                notify.setStatus(2);
                notify.setReason(failPayload.getUserReason());
                notify.setReasonDetail(failPayload.getSystemFailReason());
                redissonClient.getTopic(MqTopicConstants.VIDEO_FAST_GENERATION_RESULT)
                        .publish(JSON.toJSONString(notify));
            }
            // 营销创意失败：结算任务队列，退款并标记失败
            settleVideoProject(String.valueOf(projectId), false);
            return;
        }

        if (status == DuixTaskStatus.VIDEO_COMPLETED) {
            if (StrUtil.isBlank(callback.getVideoUrl())) {
                log.warn("[销售创作回调] 口播完成但 videoUrl 为空 projectId={}", projectId);
                return;
            }
            ctx.setMainVideoReady(true);
            ctx.setMainVideoUrl(callback.getVideoUrl().trim());
            ctx.setStage(SalesCreativePipelineContext.STAGE_WAIT_BROLL);
            Integer durationInt = null;
            if (StrUtil.isNotBlank(duration)) {
                try {
                    durationInt = Double.valueOf(duration).intValue();
                } catch (NumberFormatException ignored) {
                    // ignore
                }
            }
            videoProjectService.update(new LambdaUpdateWrapper<VideoProject>()
                    .eq(VideoProject::getId, projectId)
                    .in(VideoProject::getStatus, Arrays.asList(0, 3))
                    .set(VideoProject::getStatus, 0)
                    .set(durationInt != null, VideoProject::getDuration, durationInt)
                    .set(StrUtil.isNotBlank(callback.getResolution()), VideoProject::getResolution, callback.getResolution())
                    .set(VideoProject::getPipelineContext, SalesCreativePipelineCodec.toJson(ctx)));

            if (ownerUserId != null) {
                VideoResultNotifyMsg notify = new VideoResultNotifyMsg();
                notify.setTaskId(String.valueOf(projectId));
                notify.setUserId(ownerUserId);
                notify.setStatus(0);
                notify.setReason("口播已完成，正在合成空镜");
                enrichSalesCreativeGeneratorTiming(notify, project);
                redissonClient.getTopic(MqTopicConstants.VIDEO_FAST_GENERATION_RESULT)
                        .publish(JSON.toJSONString(notify));
            }

            SalesCreativeVideoTaskPayload resume = new SalesCreativeVideoTaskPayload();
            resume.setProjectId(projectId);
            resume.setUserId(ownerUserId);
            resume.setSseId(pipelineSseId);
            mqProducer.send(MqTopicConstants.SALES_CREATIVE_RESUME_TASK, JSON.toJSONString(resume));
            log.info(">>> [销售创作回调] 口播中间态已落库并触发合成续跑 projectId={}", projectId);
        }
    }

    /**
     * 音频回调：只处理音频完成/失败；忽略视频状态及音频「开始处理」。
     */
    private DuixTaskStatus resolveAudioCallbackStatus(String rawStatus) {
        if (StrUtil.isBlank(rawStatus)) {
            log.warn("[音频回调] status 为空，忽略");
            return null;
        }
        var optional = DuixTaskStatus.fromStatusSafe(rawStatus.trim());
        if (optional.isEmpty()) {
            log.warn("[音频回调] 未知状态 {}，忽略", rawStatus);
            return null;
        }
        DuixTaskStatus status = optional.get();
        if (status.isVideoStatus()) {
            log.info("[音频回调] 收到视频类状态 {}，忽略", rawStatus);
            return null;
        }
        if (status == DuixTaskStatus.AUDIO_PROCESSING) {
            log.info("[音频回调] 音频开始合成，忽略. status={}", rawStatus);
            return null;
        }
        if (!status.isAudioCallbackHandled()) {
            log.warn("[音频回调] 未识别的音频状态 {}，忽略", rawStatus);
            return null;
        }
        return status;
    }

    /**
     * 视频回调：处理视频开始/完成/失败；混在其中的音频开始/完成忽略；音频失败按作品失败处理。
     */
    private DuixTaskStatus resolveVideoCallbackStatus(String rawStatus) {
        if (StrUtil.isBlank(rawStatus)) {
            log.warn("[视频回调] status 为空，忽略");
            return null;
        }
        var optional = DuixTaskStatus.fromStatusSafe(rawStatus.trim());
        if (optional.isEmpty()) {
            log.warn("[视频回调] 未知状态 {}，忽略", rawStatus);
            return null;
        }
        DuixTaskStatus status = optional.get();
        if (status.isVideoCallbackIgnored()) {
            log.info("[视频回调] 音频类非失败状态 {}，忽略", rawStatus);
            return null;
        }
        if (!status.isVideoCallbackHandled()) {
            log.warn("[视频回调] 非视频回调处理范围的状态 {}，忽略", rawStatus);
            return null;
        }
        return status;
    }

    /**
     * 快速创作 v2：若训练视频/训练音色被标记为临时数据（is_tmp=1），在最终视频成功后自动删除。
     */
    private void cleanupTmpAssetsAfterVideoSuccess(VideoProject projectInfo) {
        if (projectInfo == null || projectInfo.getTrainingVideoId() == null) {
            return;
        }
        try {
            AssetTrainingVideo tv = trainingVideoService.getById(projectInfo.getTrainingVideoId());
            if (tv == null || tv.getIsTmp() == null || tv.getIsTmp() != 1) {
                return;
            }
            Long voiceId = tv.getVoiceId();
            trainingVideoService.removeById(tv.getId());
            if (voiceId != null) {
                AssetVoice voice = assetVoiceService.getById(voiceId);
                if (voice != null && voice.getIsTmp() != null && voice.getIsTmp() == 1) {
                    assetVoiceService.removeById(voice.getId());
                }
            }
            log.info(">>> [视频回调] 临时训练资源已清理. projectId={}, trainingVideoId={}, voiceId={}",
                    projectInfo.getId(), tv.getId(), voiceId);
        } catch (Exception ex) {
            // 清理失败不影响主流程成功态
            log.warn(">>> [视频回调] 清理临时训练资源失败, projectId={}", projectInfo.getId(), ex);
        }
    }

    private void settleVideoProject(String projectIdStr, boolean success) {
        if (projectIdStr == null) {
            return;
        }
        Long projectId;
        try {
            projectId = Long.parseLong(projectIdStr);
        } catch (NumberFormatException e) {
            log.warn(">>>> task_queue settle video invalid projectId={}", projectIdStr);
            return;
        }
        try {
            VideoProject project = videoProjectService.getById(projectId);
            if (project == null) {
                return;
            }
            String taskType = TaskQueueTypeResolver.resolveVideoProjectTaskType(project.getCreateType());
            taskQueueService.settle(taskType, projectId, success);
        } catch (Exception e) {
            log.warn(">>>> task_queue settle video error projectId={}", projectId, e);
        }
    }

    /**
     * 在第三方回调告知「生成中」时，兜底同步 t_sys_task_queue 的状态为处理中。
     * markProcessing 内部有条件检查（仅当 status=QUEUED 时才更新），多次调用安全。
     */
    private void markTaskQueueProcessing(String projectIdStr) {
        if (projectIdStr == null) {
            return;
        }
        Long projectId;
        try {
            projectId = Long.parseLong(projectIdStr);
        } catch (NumberFormatException e) {
            log.warn(">>>> task_queue markProcessing video invalid projectId={}", projectIdStr);
            return;
        }
        try {
            VideoProject project = videoProjectService.getById(projectId);
            if (project == null) {
                return;
            }
            String taskType = TaskQueueTypeResolver.resolveVideoProjectTaskType(project.getCreateType());
            taskQueueService.markProcessing(taskType, projectId);
        } catch (Exception e) {
            log.warn(">>>> task_queue markProcessing video error projectId={}", projectId, e);
        }
    }

    private void warnIfCallbackSseIdUserMismatch(String callbackSseId, Long ownerUserId, String scene) {
        if (StrUtil.isBlank(callbackSseId) || ownerUserId == null) {
            return;
        }
        Long urlUserId = SseSessionIds.parseUserId(callbackSseId);
        if (urlUserId != null && !Objects.equals(urlUserId, ownerUserId)) {
            log.warn(">>> [{}] 回调 URL sseId 与任务 owner 不一致，SSE 已按 DB userId={} 路由，忽略 URL sseId={}",
                    scene, ownerUserId, callbackSseId);
        }
    }

    private void enrichSalesCreativeGeneratorTiming(VideoResultNotifyMsg notify, VideoProject project) {
        if (notify == null || project == null) {
            return;
        }
        Long totalTime = project.getGeneratorTotalTime();
        if (totalTime == null || totalTime <= 0) {
            totalTime = SalesCreativeConstants.DEFAULT_GENERATOR_TOTAL_SECONDS;
        }
        notify.setGeneratorTotalTime(totalTime);
        if (project.getGeneratorStartTime() != null) {
            notify.setGeneratorStartTime(formatter.format(project.getGeneratorStartTime()));
        }
    }
}