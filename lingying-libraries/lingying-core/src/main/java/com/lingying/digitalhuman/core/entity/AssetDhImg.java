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
 * 数字图片
 * </p>
 *
 * @author codegen
 * @since 2026-05-11
 */
@Getter
@Setter
@ToString
@TableName("t_asset_dh_img")
@Schema(name = "AssetDhImg", description = "数字图片")
public class AssetDhImg implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 唯一ID
     */
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    @Schema(description = "唯一ID")
    private Long id;

    /**
     * 数字人ID（t_asset_digital_human）
     */
    @TableField("dh_id")
    @Schema(description = "数字人ID（t_asset_digital_human）")
    private Long dhId;

    /**
     * 是否是主图 1 是 0 否
     */
    @TableField("is_main")
    @Schema(description = "是否是主图 1 是 0 否")
    private Integer isMain;

    /**
     * 照片URL
     */
    @TableField("img_url")
    @Schema(description = "照片URL")
    private String imgUrl;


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
}
