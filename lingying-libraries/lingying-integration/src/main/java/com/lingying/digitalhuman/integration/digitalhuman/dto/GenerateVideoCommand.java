package com.lingying.digitalhuman.integration.digitalhuman.dto;

import lombok.Builder;
import lombok.Data;

/**
 * 文案驱动口播视频生成命令（厂商无关）。
 */
@Data
@Builder
public class GenerateVideoCommand {

    /** 数字人模型 ID（第三方 model_id） */
    private String modelId;

    /**
     * 参考音频 URL，用于驱动口型/音色。
     * 对应业务 {@code result_audio_url}，映射 Duix {@code reference_audio_url}。
     */
    private String referenceAudioUrl;

    /** 口播文案 */
    private String text;

    /** 语速等扩展参数（厂商原样透传） */
    private String speed;

    /** 风格/情绪指令（厂商原样透传） */
    private String instruct;

    /** 任务完成回调 URL */
    private String callbackUrl;
}
