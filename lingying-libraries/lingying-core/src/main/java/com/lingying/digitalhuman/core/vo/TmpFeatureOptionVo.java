package com.lingying.digitalhuman.core.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "TmpFeatureOptionVo", description = "临时功能限额-功能选项")
public class TmpFeatureOptionVo {

    @Schema(description = "功能编码", example = "TEXT_GEN_DH")
    private String code;

    @Schema(description = "功能中文名称", example = "文生数字人")
    private String label;
}
