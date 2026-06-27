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
 * 视频创作草稿表
 * </p>
 *
 * @author codegen
 * @since 2026-05-11
 */
@Getter
@Setter
@ToString
@TableName("t_video_draft")
@Schema(name = "VideoDraft", description = "视频创作草稿表")
public class VideoDraft implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 草稿ID
     */
    @Schema(description = "草稿ID")
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 用户ID
     */
    @TableField(value = "user_id", fill = FieldFill.INSERT)
    @Schema(description = "用户ID")
    private Long userId;

    /**
     * 草稿/视频标题
     */
    @TableField("title")
    @Schema(description = "草稿/视频标题")
    private String title;

    /**
     * 选中的数字人ID
     */
    @TableField("digital_human_id")
    @Schema(description = "选中的数字人ID")
    private Long digitalHumanId;

    /**
     * 选中的音色ID
     */
    @TableField("voice_id")
    @Schema(description = "选中的音色ID")
    private Long voiceId;

    /**
     * 口播文案
     */
    @TableField("script_text")
    @Schema(description = "口播文案")
    private String scriptText;


    @Schema(description = "创建时间")
    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @Schema(description = "更新时间")
    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    /**
     * 情感基调（参数待定）
     */
    @TableField("emotional_tone")
    @Schema(description = "情感基调（参数待定）")
    private String emotionalTone;

    /**
     * 语调
     */
    @TableField("voice_tone")
    @Schema(description = "语调")
    private String voiceTone;

    /**
     * 语速
     */
    @TableField("voice_speed")
    @Schema(description = "语速")
    private String voiceSpeed;

    /**
     * 预览视频URL
     */
    @TableField("video_url")
    @Schema(description = "预览视频URL")
    private String videoUrl;
}
