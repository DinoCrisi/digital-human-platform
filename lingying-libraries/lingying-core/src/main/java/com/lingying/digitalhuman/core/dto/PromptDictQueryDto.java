package com.lingying.digitalhuman.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 提示词字典列表查询
 */
@Data
public class PromptDictQueryDto {

    @NotNull(message = "字典类型不能为空")
    @Schema(description = "类型：1-情感基调 2-图片风格 3-语调  4-行业 5-场景 6-语气风格")
    private Integer dictType;
}
