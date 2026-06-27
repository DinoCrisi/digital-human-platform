package com.lingying.digitalhuman.schedule.salescreative.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Schema(description = "单条空镜插入片段")
public class SalesBrollComposeInsert {

    private String shotId;

    @NotBlank
    @Schema(description = "空镜 mp4 URL")
    private String brollVideoUrl;

    @NotNull
    @Schema(description = "插入首帧（含）")
    private Integer insertStartFrame;

    @NotNull
    @Schema(description = "插入尾帧（含）")
    private Integer insertEndFrame;

    @Schema(description = "口播锚点句（与规划 JSON 中 scriptAnchor 一致，用于合成时对齐时间轴）")
    private String scriptAnchor;
}
