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
 * 图片生成任务表
 * </p>
 *
 * @author codegen
 * @since 2026-05-18
 */
@Getter
@Setter
@ToString
@TableName("t_asset_img")
@Schema(name = "AssetImg", description = "图片生成任务表")
public class AssetImg implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 主键ID
     */
    @TableId("id")
    @Schema(description = "主键ID")
    private Long id;

    /**
     * 生成的图片URL
     */
    @TableField("img_url")
    @Schema(description = "生成的图片URL")
    private String imgUrl;

    /**
     * 状态 0 生成中  1 生成成功 2 生成失败
     */
    @TableField("status")
    @Schema(description = "状态 0 生成中  1 生成成功 2 生成失败")
    private Integer status;

    @TableField("ai_provider_code")
    @Schema(description = "文生图 AI 厂商编码")
    private String aiProviderCode;

    @TableField("task_type")
    @Schema(description = "任务类型：TEXT_GEN / IMG_OPTIMIZE")
    private String taskType;

    @TableField("source_img_url")
    @Schema(description = "图片优化源图 URL")
    private String sourceImgUrl;

    @TableField("error_msg")
    @Schema(description = "失败详情")
    private String errorMsg;

    /**
     * 软删除标记
     */
    @TableLogic
    @TableField(value = "is_deleted", fill =  FieldFill.INSERT)
    @Schema(description = "软删除标记")
    private Integer isDeleted;

    /**
     * 创建时间
     */
    @TableField(value = "created_at", fill = FieldFill.INSERT)
    @Schema(description = "创建时间")
    private LocalDateTime createdAt;
}
