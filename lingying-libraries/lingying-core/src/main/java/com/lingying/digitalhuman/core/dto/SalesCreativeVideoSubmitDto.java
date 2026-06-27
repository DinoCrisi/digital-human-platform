package com.lingying.digitalhuman.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;

/**
 * 销售创作台一体化视频任务提交参数（空镜 + 图生数字人 + 口播 + 合成）。
 */
@Getter
@Setter
@Schema(name = "SalesCreativeVideoSubmitDto", description = "销售创作台一体化视频任务")
public class SalesCreativeVideoSubmitDto implements Serializable {

    @NotBlank(message = "视频名称不能为空")
    @Schema(description = "视频名称")
    private String title;

    @NotBlank(message = "口播文案不能为空")
    @Schema(description = "口播文案")
    private String scriptText;

    @NotNull(message = "音色ID不能为空")
    @Schema(description = "音色 ID（使用已有音色，不自动克隆）")
    private Long voiceId;

    @NotNull(message = "语调ID不能为空")
    @Schema(description = "情感基调/语调 ID")
    private Long voiceToneId;

    @Schema(description = "语速，默认 1.0")
    private BigDecimal voiceSpeed;

    @Schema(description = "空镜时间轴帧率，默认 30")
    private Integer timelineFps = 30;

    @Valid
    @NotNull(message = "图生数字人参数不能为空")
    @Schema(description = "图生数字人参数")
    private ImgGenDHDto digitalHuman;
}
