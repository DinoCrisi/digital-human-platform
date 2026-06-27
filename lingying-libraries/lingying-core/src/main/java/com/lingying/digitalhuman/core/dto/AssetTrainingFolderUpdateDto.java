package com.lingying.digitalhuman.core.dto;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.io.Serializable;

/**
 * <p>
 * 训练视频文件夹表
 * </p>
 *
 * @author codegen
 * @since 2026-04-29
 */
@Getter
@Setter
@TableName("t_asset_training_folder")
@Schema(name = "AssetTrainingFolderUpdateDto", description = "训练视频文件夹表")
public class AssetTrainingFolderUpdateDto implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotNull(message = "文件夹ID不能为空")
    @Schema(description = "文件夹ID")
    @TableId(value = "id")
    private Long id;

    @NotBlank(message = "文件夹名称不能为空")
    @Schema(description = "文件夹名称(如: 陆川, 李明)，默认文件夹也允许修改名称")
    @TableField("name")
    private String name;

}
