package com.lingying.digitalhuman.integration.digitalhuman.duix;

import cn.hutool.core.util.StrUtil;
import com.lingying.digitalhuman.integration.digitalhuman.dto.*;
import com.lingying.digitalhuman.integration.duix.DuixAvatarSdk;

import java.util.Locale;
import java.util.Map;

/**
 * Duix HTTP DTO 与数字人域中立 DTO 的双向映射（仅 duix 包使用）。
 */
public final class DuixDtoMapper {

    private DuixDtoMapper() {
    }

    /** 中立命令 → Duix 训练模型请求体。 */
    public static DuixAvatarSdk.TrainModelRequest toDuix(TrainModelCommand cmd) {
        DuixAvatarSdk.TrainModelRequest req = new DuixAvatarSdk.TrainModelRequest();
        req.setVideoUrl(cmd.getVideoUrl());
        req.setModelName(cmd.getModelName());
        return req;
    }

    /** Duix 训练响应 → {@link IntegrationResult}{@code <TrainModelResult>}。 */
    public static IntegrationResult<TrainModelResult> fromDuixTrainModel(
            DuixAvatarSdk.ApiResponse<DuixAvatarSdk.TrainModelData> resp) {
        IntegrationResult<TrainModelResult> result = new IntegrationResult<>();
        if (resp == null) {
            result.setCode(-1);
            result.setMessage("空响应");
            return result;
        }
        result.setCode(resp.getCode());
        result.setMessage(resp.getMessage());
        if (resp.getData() != null) {
            DuixAvatarSdk.TrainModelData d = resp.getData();
            result.setData(TrainModelResult.builder()
                    .modelId(d.getModelId())
                    .referenceAudioUrl(d.getOssAudioUrl())
                    .legacyVoiceId(d.getVoiceId())
                    .build());
        }
        return result;
    }

    /** 中立口播视频命令 → Duix 请求体。 */
    public static DuixAvatarSdk.GenerateVideoRequest toDuix(GenerateVideoCommand cmd) {
        return DuixAvatarSdk.GenerateVideoRequest.builder()
                .modelId(cmd.getModelId())
                .referenceAudioUrl(cmd.getReferenceAudioUrl())
                .text(cmd.getText())
                .speed(cmd.getSpeed())
                .instruct(cmd.getInstruct())
                .callbackUrl(cmd.getCallbackUrl())
                .build();
    }

    /** 中立快速口播命令 → Duix 请求体。 */
    public static DuixAvatarSdk.FastGenerateVideoRequest toDuix(FastGenerateVideoCommand cmd) {
        return DuixAvatarSdk.FastGenerateVideoRequest.builder()
                .modelId(cmd.getModelId())
                .audioUrl(cmd.getAudioUrl())
                .text(cmd.getText())
                .callbackUrl(cmd.getCallbackUrl())
                .build();
    }

    /** 中立 TTS 命令 → Duix 请求体。 */
    public static DuixAvatarSdk.GenerateAudioRequest toDuix(GenerateAudioCommand cmd) {
        return DuixAvatarSdk.GenerateAudioRequest.builder()
                .referenceAudioUrl(cmd.getReferenceAudioUrl())
                .text(cmd.getText())
                .callbackUrl(cmd.getCallbackUrl())
                .build();
    }

    /** Duix 视频/快速视频提交响应 → 中立任务结果。 */
    public static IntegrationResult<SubmitTaskResult> fromDuixVideo(
            DuixAvatarSdk.ApiResponse<DuixAvatarSdk.GenerateVideoData> resp) {
        IntegrationResult<SubmitTaskResult> result = envelope(resp);
        if (resp != null && resp.getData() != null) {
            DuixAvatarSdk.GenerateVideoData d = resp.getData();
            result.setData(SubmitTaskResult.builder()
                    .taskId(d.getVideoId())
                    .taskCode(d.getTaskCode())
                    .status(d.getStatus())
                    .build());
        }
        return result;
    }

    /** Duix 音频提交响应 → 中立任务结果。 */
    public static IntegrationResult<SubmitTaskResult> fromDuixAudio(
            DuixAvatarSdk.ApiResponse<DuixAvatarSdk.GenerateAudioData> resp) {
        IntegrationResult<SubmitTaskResult> result = envelope(resp);
        if (resp != null && resp.getData() != null) {
            DuixAvatarSdk.GenerateAudioData d = resp.getData();
            result.setData(SubmitTaskResult.builder()
                    .taskId(d.getAudioId())
                    .status(d.getStatus())
                    .build());
        }
        return result;
    }

    /** Duix 任务状态响应 → 中立状态结果。 */
    public static IntegrationResult<TaskStatusResult> fromDuixTaskStatus(
            DuixAvatarSdk.ApiResponse<DuixAvatarSdk.TaskStatusPollData> resp) {
        IntegrationResult<TaskStatusResult> result = new IntegrationResult<>();
        if (resp == null) {
            result.setCode(-1);
            result.setMessage("空响应");
            return result;
        }
        result.setCode(resp.getCode());
        result.setMessage(resp.getMessage());
        DuixAvatarSdk.TaskStatusPollData pollData = resp.getData();
        if (pollData != null) {
            result.setData(TaskStatusResult.builder()
                    .status(mapTaskStatus(pollData.getStatus()))
                    .progress(pollData.getProgress())
                    .message(pollData.getMsg())
                    .videoId(pollData.getVideoId())
                    .videoUrl(pollData.getVideoUrl())
                    .build());
            return result;
        }
        // 信封成功但 data 缺失：不可判定为失败，避免补偿误杀长时任务
        result.setData(TaskStatusResult.builder()
                .status(IntegrationTaskStatus.UNKNOWN)
                .message(StrUtil.blankToDefault(resp.getMessage(), "任务状态数据为空"))
                .build());
        return result;
    }

    /** Duix 视频详情 Map → 中立视频元信息。 */
    public static IntegrationResult<VideoInfoResult> fromDuixVideoInfo(
            DuixAvatarSdk.ApiResponse<Map<String, Object>> resp) {
        IntegrationResult<VideoInfoResult> result = envelope(resp);
        if (resp != null && resp.getData() != null) {
            Map<String, Object> data = resp.getData();
            Object url = data.get("video_url");
            if (url == null) {
                url = data.get("videoUrl");
            }
            Object duration = data.get("duration");
            Object resolution = data.get("resolution");
            result.setData(VideoInfoResult.builder()
                    .videoUrl(url != null ? String.valueOf(url) : null)
                    .duration(duration != null ? String.valueOf(duration) : null)
                    .resolution(resolution != null ? String.valueOf(resolution) : null)
                    .build());
        }
        return result;
    }

    /** Duix status 字段（字符串或数值）→ 中立枚举。 */
    static IntegrationTaskStatus mapTaskStatus(Object rawStatus) {
        if (rawStatus == null) {
            return IntegrationTaskStatus.UNKNOWN;
        }
        if (rawStatus instanceof Number number) {
            return mapNumericTaskStatus(number.intValue());
        }
        String text = String.valueOf(rawStatus).trim();
        if (text.isEmpty()) {
            return IntegrationTaskStatus.UNKNOWN;
        }
        try {
            return mapNumericTaskStatus(Integer.parseInt(text));
        } catch (NumberFormatException ignored) {
            return mapStringTaskStatus(text);
        }
    }

    /** Duix 数值状态 → 中立枚举（0/1 处理中，2 完成，3 失败，其余未知）。 */
    private static IntegrationTaskStatus mapNumericTaskStatus(int duixStatus) {
        return switch (duixStatus) {
            case 0, 1 -> IntegrationTaskStatus.PROCESSING;
            case 2 -> IntegrationTaskStatus.COMPLETED;
            case 3 -> IntegrationTaskStatus.FAILED;
            default -> IntegrationTaskStatus.UNKNOWN;
        };
    }

    private static IntegrationTaskStatus mapStringTaskStatus(String rawStatus) {
        return switch (rawStatus.toLowerCase(Locale.ROOT)) {
            case "completed", "success", "done", "finish", "finished" -> IntegrationTaskStatus.COMPLETED;
            case "failed", "failure", "error" -> IntegrationTaskStatus.FAILED;
            case "pending", "processing", "running", "in_progress", "in progress" -> IntegrationTaskStatus.PROCESSING;
            default -> IntegrationTaskStatus.UNKNOWN;
        };
    }

    /** 仅复制 code/message 的空信封。 */
    private static <T> IntegrationResult<T> envelope(DuixAvatarSdk.ApiResponse<?> resp) {
        IntegrationResult<T> result = new IntegrationResult<>();
        if (resp == null) {
            result.setCode(-1);
            result.setMessage("空响应");
            return result;
        }
        result.setCode(resp.getCode());
        result.setMessage(resp.getMessage());
        return result;
    }
}
