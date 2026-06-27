package com.lingying.digitalhuman.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 文生图任务查询
 */
@Data
@Schema(name = "AssetImgTaskDto", description = "文生图任务查询")
public class AssetImgTaskDto {

    @NotNull(message = "图片任务ID不能为空")
    @Schema(description = "图片任务ID（t_asset_img.id）")
    private Long id;
}
