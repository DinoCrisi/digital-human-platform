package com.lingying.digitalhuman.core.vo;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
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
@Schema(name = "AssetTrainingFolderVo", description = "训练视频文件夹表")
public class AssetTrainingFolderVo implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "文件夹ID")
    @TableId(value = "id")
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long id;

    @Schema(description = "文件夹名称(如: 陆川, 李明)")
    @TableField("name")
    private String name;

    @Schema(description = "授权视频url")
    @TableField("licensed_video_url")
    private String licensedVideoUrl;

    @Schema(description = "是否是默认文件夹：1-是，0-否")
    @TableField("is_default")
    private Integer isDefault;

    @Schema(description = "文件夹内容数")
    private Integer totalItems;

    @Schema(description = "创建时间")
    @TableField("created_at")
    private LocalDateTime createdAt;

    @Schema(description = "更新时间")
    @TableField("updated_at")
    private LocalDateTime updatedAt;
}
