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
 * 训练视频素材库表
 * </p>
 *
 * @author codegen
 * @since 2026-04-29
 */
@Getter
@Setter
@TableName("t_asset_training_video")
@Schema(name = "AssetTrainingVideoVo", description = "训练视频素材库表")
public class AssetTrainingVideoVo implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "视频唯一标识")
    @TableId(value = "id")
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long id;

    @Schema(description = "绑定音色ID（t_asset_voice）")
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long voiceId;

    @Schema(description = "音色名")
    private String voiceName;

    @Schema(description = "所属文件夹ID (0表示未分类/根目录)")
    @TableField("folder_id")
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long folderId;

    @Schema(description = "所属文件夹名 ")
    private String folderName;

    @Schema(description = "视频名称(原文件名)")
    @TableField("name")
    private String name;

    @Schema(description = "视频存储URL")
    @TableField("video_url")
    private String videoUrl;

    @Schema(description = "视频时长(秒)")
    @TableField("duration")
    private Integer duration;

    @Schema(description = "文件大小(字节)")
    @TableField("file_size")
    private Long fileSize;

    @Schema(description = "状态: 0 未授权 1 授权中 2 授权成功 3 授权失败")
    @TableField("status")
    private Integer status;

    @Schema(description = "授权视频url")
    @TableField("licensed_video_url")
    private String licensedVideoUrl;

    @Schema(description = "异常信息")
    @TableField("error_msg")
    private String errorMsg;

    @Schema(description = "失败原因（用户可读）")
    private String userErrorMsg;

    @Schema(description = "训练视频状态 0 未训练 1 已训练 2 训练失败")
    @TableField("training_status")
    private Integer trainingStatus;

    @Schema(description = "第三方ID(AI那边的模型ID)")
    private String thirdpartyId;

    @Schema(description = "数字人训练厂商编码")
    private String dhProviderCode;

    @Schema(description = "上传时间")
    @TableField("created_at")
    private LocalDateTime createdAt;

    @Schema(description = "更新时间")
    @TableField("updated_at")
    private LocalDateTime updatedAt;
}
