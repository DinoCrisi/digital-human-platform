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
 * 数字人使用次数统计
 * </p>
 *
 * @author codegen
 * @since 2026-05-15
 */
@Getter
@Setter
@ToString
@TableName("t_asset_dh_use_count")
@Schema(name = "AssetDhUseCount", description = "数字人使用次数统计")
public class AssetDhUseCount implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 主键ID
     */
    @TableId("id")
    @Schema(description = "主键ID")
    private Long id;

    /**
     * 数字人ID（t_asset_digital_human）
     */
    @TableField("digital_human_id")
    @Schema(description = "数字人ID（t_asset_digital_human）")
    private Long digitalHumanId;

    /**
     * 最后使用时间
     */
    @TableField("last_use_time")
    @Schema(description = "最后使用时间")
    private LocalDateTime lastUseTime;

    /**
     * 使用次数统计
     */
    @TableField("use_count")
    @Schema(description = "使用次数统计")
    private Long useCount;

    /**
     * 用户ID
     */
    @TableField("user_id")
    @Schema(description = "用户ID")
    private Long userId;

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

    /**
     * 更新时间
     */
    @TableField(value = "update_at",fill =  FieldFill.INSERT_UPDATE)
    @Schema(description = "更新时间")
    private LocalDateTime updateAt;
}
