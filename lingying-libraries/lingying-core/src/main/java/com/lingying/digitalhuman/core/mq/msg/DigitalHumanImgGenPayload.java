package com.lingying.digitalhuman.core.mq.msg;

import lombok.Data;

import java.util.List;

/**
 * 图生数字人异步任务载荷（web -> schedule）
 */
@Data
public class DigitalHumanImgGenPayload {

    private String sseId;

    private String taskId;

    private Long digitalHumanId;

    private Long userId;

    /**
     * 正脸照片 URL（图生视频主参考图）
     */
    private String frontalPhotoUrl;

    /**
     * 其他角度照片 URL（可选，作为额外 reference_image）
     */
    private List<String> otherPhotoUrls;

    /**
     * 授权视频 URL（预留，当前流程不使用）
     */
    private String licencesVideoUrl;

    /**
     * 图生视频画面/表演描述（可选，优先作为主描述；系统会自动在其后拼接跟图、画质、无字幕等约束）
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
     * 图生视频模型 code（t_ai_model.model_code，兼容字段）
     */
    private String videoModelCode;

    private String aiProviderCode;

    private String dhProviderCode;
}
