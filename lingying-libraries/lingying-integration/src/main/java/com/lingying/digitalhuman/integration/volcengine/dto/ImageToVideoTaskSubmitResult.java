package com.lingying.digitalhuman.integration.volcengine.dto;

import lombok.Builder;
import lombok.Data;

/**
 * 图生视频任务提交结果
 */
@Data
@Builder
public class ImageToVideoTaskSubmitResult {

    private String taskId;
}
