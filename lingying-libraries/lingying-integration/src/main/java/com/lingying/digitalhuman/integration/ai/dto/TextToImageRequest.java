package com.lingying.digitalhuman.integration.ai.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;

/**
 * 文生图请求（厂商无关 SPI 契约）。
 */
@Data
@Builder(toBuilder = true)
public class TextToImageRequest {

    /** 提示词（必填） */
    private String prompt;

    /** 模型 ID（t_ai_model.model_code），必填 */
    private String model;

    /**
     * 宽高比，如 1:1、16:9、9:16；由厂商 adapter 解析为具体 size。
     */
    private String aspectRatio;

    /**
     * 输出尺寸（厂商 API 格式，如 1920x1920）；通常由 adapter 根据 aspectRatio 填充。
     */
    private String size;

    /** 响应格式：url / b64_json */
    private String responseFormat;

    private Integer seed;

    private Double guidanceScale;

    private Boolean watermark;

    /** 参考图 URL 列表（图生图 / 多图参考，可选） */
    private List<String> referenceImageUrls;
}
