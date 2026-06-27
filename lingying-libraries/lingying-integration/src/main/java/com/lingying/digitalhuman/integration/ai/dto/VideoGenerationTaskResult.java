package com.lingying.digitalhuman.integration.ai.dto;

import lombok.Builder;
import lombok.Data;

/**
 * 图生视频任务查询结果（厂商无关 SPI 契约）。
 */
@Data
@Builder
public class VideoGenerationTaskResult {

    private String taskId;

    /** 厂商原始状态字符串 */
    private String status;

    private AiAsyncTaskStatus taskStatus;

    private String model;

    private String videoUrl;

    private String lastFrameUrl;

    private String fileUrl;

    private String errorCode;

    private String errorMessage;

    private Long createdAt;

    private Long updatedAt;
}
