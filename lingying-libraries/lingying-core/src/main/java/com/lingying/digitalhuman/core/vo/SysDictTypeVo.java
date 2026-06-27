package com.lingying.digitalhuman.core.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 系统字典类型（编码 + 名称）
 */
@Data
@Schema(description = "系统字典类型")
public class SysDictTypeVo {

    @Schema(description = "字典编码", example = "age_range")
    private String dictCode;

    @Schema(description = "字典名称", example = "年龄范围")
    private String dictName;
}
