package com.lingying.digitalhuman.schedule.salescreative.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Schema(description = "销售创作台空镜规划与生视频请求")
public class SalesBrollGenerateRequest {

    @NotBlank(message = "口播文案不能为空")
    @Schema(description = "口播文案全文")
    private String scriptText;
}
