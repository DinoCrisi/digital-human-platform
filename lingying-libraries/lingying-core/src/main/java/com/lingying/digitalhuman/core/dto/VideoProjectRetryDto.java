package com.lingying.digitalhuman.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/**
 * 作品重试请求
 */
@Getter
@Setter
@Schema(name = "VideoProjectRetryDto", description = "作品生成失败后的重试请求（mode：auto/forceNormal/forceV2；forceFast 已废弃）")
public class VideoProjectRetryDto {

    @NotNull(message = "projectId 不能为空")
    @Schema(description = "作品ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long projectId;

    @NotBlank(message = "mode 不能为空")
    @Schema(description = "重试模式：auto（推荐）/ forceNormal / forceV2；forceFast 已废弃", example = "auto")
    private String mode = "auto";

    @Schema(description = "可选：指定 SSE id（不传则使用当前会话 sseId）")
    private String sseId;
}

