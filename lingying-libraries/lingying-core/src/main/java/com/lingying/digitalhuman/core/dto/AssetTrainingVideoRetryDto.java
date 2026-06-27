package com.lingying.digitalhuman.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/**
 * 训练视频重试请求
 */
@Getter
@Setter
@Schema(name = "AssetTrainingVideoRetryDto", description = "训练视频失败后重试请求")
public class AssetTrainingVideoRetryDto {

    @NotNull(message = "videoId 不能为空")
    @Schema(description = "训练视频ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long videoId;

    @Schema(description = "可选：指定 SSE id（不传则使用当前会话 sseId）")
    private String sseId;
}

