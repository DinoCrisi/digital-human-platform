package com.lingying.digitalhuman.core.dto;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * <p>
 * 训练视频素材库表
 * </p>
 *
 * @author codegen
 * @since 2026-04-29
 */
@Getter
@Setter
@TableName("t_asset_training_video")
@Schema(name = "AssetTrainingVideoSaveDto", description = "训练视频素材库表")
public class AssetTrainingVideoSaveDto implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "所属文件夹ID (0表示未分类/根目录)")
    @NotNull(message = "文件夹ID不能为空")
    @TableField("folder_id")
    private Long folderId;

    @Schema(description = "视频名称(原文件名)")
    @Size(max = 50, message = "视频名称长度不能超过50个字符")
    @NotEmpty(message = "视频名称(原文件名)不能为空")
    @TableField("name")
    private String name;

    @Schema(description = "视频存储URL")
    @NotEmpty(message = "视频存储URL不能为空")
    @TableField("video_url")
    private String videoUrl;

    @NotNull(message = "视频时长不能为空")
    @Schema(description = "视频时长(秒)")
    @TableField("duration")
    private Integer duration;

    @NotNull(message = "文件大小不能为空")
    @Schema(description = "文件大小(字节)")
    @TableField("file_size")
    private Long fileSize;

    @Schema(description = "是否临时训练视频：1 临时 0 正式（默认 0）")
    @TableField("is_tmp")
    private Integer isTmp;

}
