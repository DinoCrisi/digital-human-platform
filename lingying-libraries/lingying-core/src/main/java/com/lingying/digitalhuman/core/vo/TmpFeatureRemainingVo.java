package com.lingying.digitalhuman.core.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "TmpFeatureRemainingVo", description = "临时功能限额-当前用户各功能剩余次数")
public class TmpFeatureRemainingVo {

    @Schema(description = "功能编码", example = "TEXT_GEN_DH")
    private String featureCode;

    @Schema(description = "功能中文名称", example = "文生数字人")
    private String featureLabel;

    @Schema(description = "已使用次数", example = "2")
    private Integer usedCount;

    @Schema(description = "最大可用次数", example = "5")
    private Integer maxLimit;

    @Schema(description = "剩余可用次数", example = "3")
    private Integer remaining;
}
