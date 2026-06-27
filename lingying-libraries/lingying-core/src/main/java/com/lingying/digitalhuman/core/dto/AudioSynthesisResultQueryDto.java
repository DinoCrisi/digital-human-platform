package com.lingying.digitalhuman.core.dto;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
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
@Schema(name = "AudioSynthesisResultQueryDto", description = "语音合成记录表")
public class AudioSynthesisResultQueryDto implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotNull(message = "语音合成记录ID不能为空")
    @Schema(description = "主键ID")
    @TableId(value = "id")
    private Long id;

}
