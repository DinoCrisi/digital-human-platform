package com.lingying.digitalhuman.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * AI 模型列表查询
 */
@Data
public class AiModelQueryDto {

    @NotNull(message = "模型类型不能为空")
    @Schema(description = "模型类型：1-图片模型 2-视频模型")
    private Integer modelType;
}
