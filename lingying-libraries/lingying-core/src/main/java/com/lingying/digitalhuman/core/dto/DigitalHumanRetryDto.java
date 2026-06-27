package com.lingying.digitalhuman.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/**
 * 数字人重试请求
 */
@Getter
@Setter
@Schema(name = "DigitalHumanRetryDto", description = "数字人生成失败后的重试请求（支持 resume/restart）")
public class DigitalHumanRetryDto {

    @NotNull(message = "digitalHumanId 不能为空")
    @Schema(description = "数字人ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long digitalHumanId;

    @NotBlank(message = "mode 不能为空")
    @Schema(description = "重试模式：restart-重跑（默认，文生/图生会重新图生视频）；resume-续跑（仅视频生且训练视频已在 OSS 时可用）", example = "restart")
    private String mode = "restart";
}

