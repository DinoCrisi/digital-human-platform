package com.lingying.digitalhuman.integration.volcengine.mapper;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lingying.digitalhuman.integration.ai.dto.AiAsyncTaskStatus;
import com.lingying.digitalhuman.integration.ai.dto.VideoGenerationTaskResult;
import com.lingying.digitalhuman.integration.volcengine.enums.VolcContentTaskStatus;
import com.lingying.digitalhuman.integration.volcengine.portable.PortableRealPersonImageToVideoService;

/**
 * ?????????? JSON ? ?? DTO?
 */
public final class VolcImageToVideoTaskMapper {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private VolcImageToVideoTaskMapper() {
    }

    public static VideoGenerationTaskResult fromStatusJson(String taskId, String statusJson) {
        if (StrUtil.isBlank(statusJson)) {
            return VideoGenerationTaskResult.builder()
                    .taskId(taskId)
                    .taskStatus(AiAsyncTaskStatus.UNKNOWN)
                    .build();
        }
        try {
            JsonNode root = MAPPER.readTree(statusJson);
            String statusRaw = root.path("status").asText("");
            if (StrUtil.isBlank(statusRaw)) {
                statusRaw = root.path("data").path("status").asText("");
            }
            VolcContentTaskStatus volcStatus = VolcContentTaskStatus.fromApiStatus(statusRaw);
            String videoUrl = PortableRealPersonImageToVideoService.extractVideoUrl(statusJson);
            String errMsg = root.path("error").path("message").asText("");
            if (StrUtil.isBlank(errMsg)) {
                errMsg = root.path("message").asText("");
            }
            return VideoGenerationTaskResult.builder()
                    .taskId(taskId)
                    .status(statusRaw)
                    .taskStatus(toAiStatus(volcStatus))
                    .videoUrl(videoUrl)
                    .errorMessage(StrUtil.blankToDefault(errMsg, null))
                    .build();
        } catch (Exception e) {
            return VideoGenerationTaskResult.builder()
                    .taskId(taskId)
                    .taskStatus(AiAsyncTaskStatus.UNKNOWN)
                    .errorMessage(e.getMessage())
                    .build();
        }
    }

    static AiAsyncTaskStatus toAiStatus(VolcContentTaskStatus volcStatus) {
        if (volcStatus == null) {
            return AiAsyncTaskStatus.UNKNOWN;
        }
        return switch (volcStatus) {
            case QUEUED -> AiAsyncTaskStatus.QUEUED;
            case RUNNING -> AiAsyncTaskStatus.RUNNING;
            case SUCCEEDED -> AiAsyncTaskStatus.SUCCEEDED;
            case FAILED -> AiAsyncTaskStatus.FAILED;
            case CANCELLED -> AiAsyncTaskStatus.CANCELLED;
            case UNKNOWN -> AiAsyncTaskStatus.UNKNOWN;
        };
    }
}
