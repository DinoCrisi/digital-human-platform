package com.lingying.digitalhuman.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 训练视频列表查询
 */
@Data
@Schema(name = "AssetTrainingVideoQueryDto", description = "训练视频列表查询")
public class AssetTrainingVideoQueryDto implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotNull(message = "文件夹ID不能为空")
    @Schema(description = "所属文件夹ID")
    private Long folderId;

    @Schema(description = "用户ID", hidden = true)
    private Long userId;

    @Schema(description = "关键词（视频名称模糊匹配）")
    private String keyword;

    @Schema(description = "排序：1-最近更新(updated_at 降序) 2-最早更新(updated_at 升序) 3-名称排序(name 升序)，默认 1", example = "1")
    private Integer orderBy;
}
