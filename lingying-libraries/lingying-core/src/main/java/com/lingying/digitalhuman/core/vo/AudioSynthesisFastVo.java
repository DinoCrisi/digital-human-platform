package com.lingying.digitalhuman.core.vo;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serializable;
import java.time.LocalDateTime;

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
@Schema(name = "AudioSynthesisFastVo", description = "语音合成记录表")
public class AudioSynthesisFastVo implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "主键ID")
    @TableId(value = "id")
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long id;

    @Schema(description = "原音音频URL")
    @TableField("source_audio_url")
    private String sourceAudioUrl;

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

    @Schema(description = "合成失败原因说明")
    @TableField("error_msg")
    private String errorMsg;

    @Schema(description = "提交合成的时间")
    @TableField("created_at")
    private LocalDateTime createdAt;

    @Schema(description = "更新时间")
    @TableField("updated_at")
    private LocalDateTime updatedAt;
}
