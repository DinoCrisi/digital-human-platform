package com.lingying.digitalhuman.core.dto;

import com.lingying.digitalhuman.core.base.BasePageDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 训练视频文件夹列表查询
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(name = "AssetTrainingFolderQueryDto", description = "训练视频文件夹分页查询")
public class AssetTrainingFolderQueryDto extends BasePageDto {

    private static final long serialVersionUID = 1L;

    @Schema(description = "用户ID", hidden = true)
    private Long userId;

    @Schema(description = "关键词（文件夹名称模糊匹配）")
    private String keyword;
}
