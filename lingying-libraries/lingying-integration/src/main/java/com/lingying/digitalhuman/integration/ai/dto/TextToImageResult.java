package com.lingying.digitalhuman.integration.ai.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;

/**
 * 文生图 API 响应（厂商无关 SPI 契约）。
 */
@Data
@Builder
public class TextToImageResult {

    private String model;

    private Integer created;

    private List<GeneratedImage> images;

    @Data
    @Builder
    public static class GeneratedImage {

        private String url;

        private String b64Json;

        private String size;
    }
}
