package com.lingying.digitalhuman.core.mq.msg;

import lombok.Data;

/**
 * 文字生数字人异步任务载荷（web -> schedule）
 */
@Data
public class DigitalHumanTextGenPayload {

    private String sseId;

    private String taskId;

    private Long digitalHumanId;

    private Long userId;

    /**
     * 文生图得到的人像 URL，用于图生视频首帧
     */
    private String humanImgUrl;

    /**
     * 图生视频画面/表演描述（可选，不含口播时会自动拼接默认口播文案）
     */
    private String videoPrompt;

    /**
     * 图生视频口播正文（可选，优先于配置项 text-dh-video-spoken-script）
     */
    private String videoSpokenScript;

    /**
     * 图生视频模型 ID（t_ai_model.id）
     */
    private Long videoModelId;

    /**
     * 图生视频模型 code（火山方舟 model，来自 t_ai_model.model_code，兼容字段）
     */
    private String videoModelCode;

    private String aiProviderCode;

    private String dhProviderCode;
}
