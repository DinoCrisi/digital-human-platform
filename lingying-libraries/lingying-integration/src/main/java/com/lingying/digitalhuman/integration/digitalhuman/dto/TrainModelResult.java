package com.lingying.digitalhuman.integration.digitalhuman.dto;

import lombok.Builder;
import lombok.Data;

/**
 * 数字人模型训练结果（厂商无关）。
 */
@Data
@Builder
public class TrainModelResult {

    /** 第三方数字人模型 ID */
    private String modelId;

    /**
     * 参考音频 URL，后续口播/音频合成入参。
     * 来自 Duix {@code oss_audio_url} 等字段。
     */
    private String referenceAudioUrl;

    /**
     * Duix 历史字段 voice_id，可选写入 {@code thirdparty_id}，不参与调用链。
     */
    private String legacyVoiceId;
}
