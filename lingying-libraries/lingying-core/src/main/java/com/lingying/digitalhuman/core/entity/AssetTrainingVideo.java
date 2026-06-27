package com.lingying.digitalhuman.core.entity;

import com.baomidou.mybatisplus.annotation.*;

import java.io.Serializable;
import java.time.LocalDateTime;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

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
@Accessors(chain = true)
@Schema(name = "AssetTrainingVideo", description = "训练视频素材库表")
public class AssetTrainingVideo implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "视频唯一标识")
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    @Schema(description = "所属用户ID")
    @TableField(value = "user_id", fill = FieldFill.INSERT)
    private Long userId;

    @Schema(description = "音色ID（t_asset_voice）")
    @TableField(value = "voice_id")
    private Long voiceId;

    @Schema(description = "所属文件夹ID (0表示未分类/根目录)")
    @TableField("folder_id")
    private Long folderId;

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

    @Schema(description = "第三方ID(AI那边的模型ID)")
    @TableField("thirdparty_id")
    private String thirdpartyId;

    @Schema(description = "数字人训练厂商编码")
    @TableField("dh_provider_code")
    private String dhProviderCode;

    @Schema(description = "训练视频状态 0 未训练 1 已训练 2 训练失败")
    @TableField("training_status")
    private Integer trainingStatus;

    @TableLogic
    @Schema(description = "软删除标记 0 未删除 1 已删除")
    @TableField(value = "is_deleted", fill = FieldFill.INSERT)
    private Integer isDeleted;

    @Schema(description = "是否是临时训练视频 1 是 0 否")
    @TableField(value = "is_tmp")
    private Integer isTmp;

    @Schema(description = "授权发起时间")
    @TableField(value = "licensed_time")
    private LocalDateTime licensedTime;

    @Schema(description = "上传时间")
    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @Schema(description = "更新时间")
    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

}
