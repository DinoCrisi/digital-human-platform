package com.lingying.digitalhuman.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 音色编辑（当前支持名称，预留后续扩展字段）
 */
@Data
@Schema(name = "AssetVoiceUpdateDto", description = "音色编辑")
public class AssetVoiceUpdateDto {

    @NotNull(message = "音色ID不能为空")
    @Schema(description = "音色ID")
    private Long id;

    @NotBlank(message = "音色名称不能为空")
    @Schema(description = "音色名称")
    private String name;
}
