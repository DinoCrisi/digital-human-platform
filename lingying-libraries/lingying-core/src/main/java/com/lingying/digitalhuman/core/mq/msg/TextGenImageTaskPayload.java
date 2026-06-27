package com.lingying.digitalhuman.core.mq.msg;

import lombok.Data;

/**
 * 文生图异步任务载荷（web -> schedule）
 */
@Data
public class TextGenImageTaskPayload {

    private Long imgTaskId;

    private String sseId;

    private Long userId;

    private String prompt;

    private String modelCode;

    private String aiProviderCode;

    /** 图片宽高比（厂商无关，如 1:1、16:9） */
    private String aspectRatio;

    /** 任务类型：TEXT_GEN / IMG_OPTIMIZE */
    private String taskType;

    /** 优化任务源图 */
    private String sourceImgUrl;

    /** 优化提示词 */
    private String optimizePrompt;

    /** 优化输出尺寸 */
    private String size;

    /** 优化输出质量 */
    private String quality;

    /** 优化响应格式 */
    private String responseFormat;
}
