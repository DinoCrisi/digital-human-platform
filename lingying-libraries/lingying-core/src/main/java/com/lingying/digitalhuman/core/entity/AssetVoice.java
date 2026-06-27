package com.lingying.digitalhuman.core.entity;

import com.baomidou.mybatisplus.annotation.*;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * <p>
 * 音色库表
 * </p>
 *
 * @author codegen
 * @since 2026-05-07
 */
@Getter
@Setter
@ToString
@TableName("t_asset_voice")
@Schema(name = "AssetVoice", description = "音色库表")
public class AssetVoice implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 音色唯一标识
     */
    @Schema(description = "音色唯一标识")
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 所属用户ID (0为系统公共)
     */
    @TableField(value = "user_id", fill = FieldFill.INSERT)
    @Schema(description = "所属用户ID (0为系统公共)")
    private Long userId;

    /**
     * 音色名称
     */
    @TableField("name")
    @Schema(description = "音色名称")
    private String name;

    /**
     * 音色描述
     */
    @TableField("description")
    @Schema(description = "音色描述")
    private String description;

    /**
     * 音频文件URL
     */
    @TableField("audio_url")
    @Schema(description = "音频文件URL")
    private String audioUrl;

    /**
     * 是否公共音色: 0-否, 1-是
     */
    @TableField("is_public")
    @Schema(description = "是否公共音色: 0-否, 1-是")
    private Integer isPublic;

    @Schema(description = "是否是临时音色 1 是 0 否")
    @TableField(value = "is_tmp")
    private Integer isTmp;

    /**
     * 训练状态 0 训练中 1 训练成功 2 训练失败
     */
    @TableField("status")
    @Schema(description = "训练状态 0 训练中 1 训练成功 2 训练失败")
    private Integer status;

    /**
     * 失败原因
     */
    @TableField("error_msg")
    @Schema(description = "失败原因")
    private String errorMsg;

    @TableLogic
    @Schema(description = "软删除标记 0 未删除 1 已删除")
    @TableField(value = "is_deleted", fill = FieldFill.INSERT)
    private Integer isDeleted;

    @Schema(description = "创建时间")
    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @Schema(description = "更新时间")
    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @Schema(description = "第三方ID(AI那边的音色ID)")
    @TableField("thirdparty_id")
    private String thirdpartyId;

    @Schema(description = "音色训练数字人厂商编码")
    @TableField("dh_provider_code")
    private String dhProviderCode;
}
