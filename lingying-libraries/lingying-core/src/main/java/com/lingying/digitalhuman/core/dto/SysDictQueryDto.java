package com.lingying.digitalhuman.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 系统字典项列表查询
 */
@Data
@Schema(name = "SysDictQueryDto", description = "系统字典查询")
public class SysDictQueryDto {

    @NotBlank(message = "字典编码不能为空")
    @Schema(description = "字典编码，如 age_range、profession", example = "age_range", requiredMode = Schema.RequiredMode.REQUIRED)
    private String dictCode;
}
