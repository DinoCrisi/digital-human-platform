package com.lingying.digitalhuman.core.entity;

import com.baomidou.mybatisplus.annotation.*;

import java.io.Serializable;
import java.time.LocalDateTime;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

/**
 * <p>
 * 语音合成记录表
 * </p>
 *
 * @author codegen
 * @since 2026-04-29
 */
@Getter
@Setter
@TableName("t_audio_synthesis")
@Schema(name = "AudioSynthesis", description = "语音合成记录表")
public class AudioSynthesis implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "主键ID")
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    @Schema(description = "发起合成的用户ID")
    @TableField(value = "user_id", fill = FieldFill.INSERT)
    private Long userId;

    @Schema(description = "原音音频URL")
    @TableField("source_audio_url")
    private String sourceAudioUrl;

    @Schema(description = "已有音色库ID(为空则表示使用source_audio_url快速合成)")
    @TableField("voice_id")
    private Long voiceId;

    @Schema(description = "合成的口播文案(最多4000字)")
    @TableField("text_content")
    private String textContent;

    @Schema(description = "AI合成后的结果音频URL")
    @TableField("result_audio_url")
    private String resultAudioUrl;

    @Schema(description = "合成音频时长(秒)")
    @TableField("duration")
    private Integer duration;

    @Schema(description = "本次合成消耗的点数(如: 2点)")
    @TableField("cost_points")
    private Integer costPoints;

    @Schema(description = "状态: 0-合成中, 1-成功, 2-失败")
    @TableField("status")
    private Integer status;

    @Schema(description = "音频合成数字人厂商编码")
    @TableField("dh_provider_code")
    private String dhProviderCode;

    @Schema(description = "合成失败原因说明")
    @TableField("error_msg")
    private String errorMsg;

    @TableLogic
    @Schema(description = "软删除标记 0 未删除 1 已删除")
    @TableField(value = "is_deleted", fill = FieldFill.INSERT)
    private Integer isDeleted;

    @Schema(description = "提交合成的时间")
    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @Schema(description = "更新时间")
    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
