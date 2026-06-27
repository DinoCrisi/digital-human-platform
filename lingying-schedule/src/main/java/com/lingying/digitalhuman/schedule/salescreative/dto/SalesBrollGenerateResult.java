package com.lingying.digitalhuman.schedule.salescreative.dto;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Schema(description = "销售创作台空镜规划与 Seedance 文生视频结果")
public class SalesBrollGenerateResult {

    @Schema(description = "空镜规划 JSON 字符串（格式化）")
    private String planJson;

    @Schema(description = "空镜规划 JSON 对象")
    private JsonNode plan;

    @Schema(description = "各空镜 Seedance2 文生视频结果")
    private List<BrollVideoGenerateItem> generatedVideos = new ArrayList<>();

    @Schema(description = "sales.broll.seedance2 是否已配置并可调用")
    private boolean seedance2Configured;

    @Schema(description = "流程说明")
    private String message;
}
