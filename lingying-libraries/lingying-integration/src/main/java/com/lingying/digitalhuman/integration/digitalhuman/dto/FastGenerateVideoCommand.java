package com.lingying.digitalhuman.integration.digitalhuman.dto;

import lombok.Builder;
import lombok.Data;

/**
 * 快速口播视频生成命令：使用已有音频 URL，无需现场 TTS（厂商无关）。
 */
@Data
@Builder
public class FastGenerateVideoCommand {

    /** 数字人模型 ID */
    private String modelId;

    /** 已生成的口播音频 URL（完整成片流程中的 result_audio_url） */
    private String audioUrl;

    /** 口播文案（部分厂商用于字幕或校验） */
    private String text;

    /** 任务完成回调 URL */
    private String callbackUrl;
}
