package com.lingying.digitalhuman.schedule.salescreative.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Schema(description = "口播与空镜合成结果")
public class SalesBrollComposeResult {

    @Schema(description = "合成后视频 URL（预览/下载）")
    private String composedVideoUrl;

    @Schema(description = "原始口播视频 URL")
    private String originalVideoUrl;

    @Schema(description = "实际插入的空镜条数")
    private int appliedInsertCount;

    @Schema(description = "说明")
    private String message;
}
