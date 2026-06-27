package com.lingying.digitalhuman.core.entity;

import com.baomidou.mybatisplus.annotation.*;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * <p>
 * 数字人与音色绑定关系表
 * </p>
 *
 * @author codegen
 * @since 2026-05-15
 */
@Getter
@Setter
@ToString
@Accessors(chain = true)
@TableName("t_asset_dh_voice_relation")
@Schema(name = "AssetDhVoiceRelation", description = "数字人与音色绑定关系表")
public class AssetDhVoiceRelation implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 关系主键
     */
    @Schema(description = "关系主键")
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 数字人ID
     */
    @Schema(description = "数字人ID")
    @TableField("digital_human_id")
    private Long digitalHumanId;

    /**
     * 音色ID
     */
    @TableField("voice_id")
    @Schema(description = "音色ID")
    private Long voiceId;

    /**
     * 操作绑定的用户ID
     */
    @TableField("user_id")
    @Schema(description = "操作绑定的用户ID")
    private Long userId;

    /**
     * 绑定时间
     */
    @TableField(value = "created_at", fill = FieldFill.INSERT)
    @Schema(description = "绑定时间")
    private LocalDateTime createdAt;
}
