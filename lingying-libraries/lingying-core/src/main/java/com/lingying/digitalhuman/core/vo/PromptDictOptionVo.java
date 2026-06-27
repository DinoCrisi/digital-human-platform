package com.lingying.digitalhuman.core.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 提示词字典下拉选项
 */
@Data
public class PromptDictOptionVo {

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    @Schema(description = "字典ID")
    private Long id;

    @Schema(description = "字典名称")
    private String dictName;
}
