package com.lingying.digitalhuman.core.dto;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.io.Serializable;
import java.time.LocalDateTime;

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
@Schema(name = "AssetTrainingFolderSaveDto", description = "训练视频文件夹表")
public class AssetTrainingFolderSaveDto implements Serializable {

    private static final long serialVersionUID = 1L;

    @Size(max = 50, message = "名称长度不能超过50个字符")
    @NotBlank(message = "文件夹名称不能为空")
    @Schema(description = "文件夹名称(如: 陆川, 李明)")
    @TableField("name")
    private String name;

}
