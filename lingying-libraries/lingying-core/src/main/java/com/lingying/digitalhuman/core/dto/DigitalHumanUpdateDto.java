package com.lingying.digitalhuman.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 数字人编辑（当前支持名称，预留后续扩展字段）
 */
@Data
@Schema(name = "DigitalHumanUpdateDto", description = "数字人编辑")
public class DigitalHumanUpdateDto {

    @NotNull(message = "数字人ID不能为空")
    @Schema(description = "数字人ID")
    private Long id;

    @NotBlank(message = "数字人名称不能为空")
    @Schema(description = "数字人名称")
    private String name;
}
