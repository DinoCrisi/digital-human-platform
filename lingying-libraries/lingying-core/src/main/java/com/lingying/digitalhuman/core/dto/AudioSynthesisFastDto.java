package com.lingying.digitalhuman.core.dto;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.Getter;
import lombok.Setter;

import java.io.Serializable;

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
@Schema(name = "AudioSynthesisFastDto", description = "语音合成记录表")
public class AudioSynthesisFastDto implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotEmpty(message = "原音音频URL不能为空")
    @Schema(description = "原音音频URL")
    @TableField("source_audio_url")
    private String sourceAudioUrl;

    @NotEmpty(message = "口播文案不能为空")
    @Schema(description = "合成的口播文案(最多4000字)")
    @TableField("text_content")
    private String textContent;

}
