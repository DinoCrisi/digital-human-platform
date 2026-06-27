package com.lingying.digitalhuman.core.vo;

import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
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
@Schema(name = "AudioSynthesisResultVo", description = "语音合成记录表")
public class AudioSynthesisResultVo implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "任务状态 0 合成中 1 成功 2 失败")
    private Integer status;

    @Schema(description = "音频合成结果（合成中时为空）")
    private AudioSynthesisFastVo info;

}
