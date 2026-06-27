package com.lingying.digitalhuman.integration.digitalhuman.dto;

import lombok.Builder;
import lombok.Data;

/**
 * TTS / 口播音频生成命令（厂商无关）。
 */
@Data
@Builder
public class GenerateAudioCommand {

    /**
     * 参考音频 URL（替代第三方音色 ID）。
     * 对应业务 {@code result_audio_url}。
     */
    private String referenceAudioUrl;

    /** 待合成文案 */
    private String text;

    /** 任务完成回调 URL */
    private String callbackUrl;
}
