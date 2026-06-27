package com.lingying.digitalhuman.core.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * AI 模型下拉选项
 */
@Data
public class AiModelOptionVo {

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    @Schema(description = "模型ID")
    private Long id;

    @Schema(description = "模型名称")
    private String modelName;

    @Schema(description = "模型描述")
    private String remark;
}
