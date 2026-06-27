package com.lingying.digitalhuman.integration.ai.dto;

import lombok.Builder;
import lombok.Data;

/**
 * 图生视频任务提交请求（厂商无关 SPI 契约）。
 */
@Data
@Builder
public class ImageToVideoRequest {

    private String imageUrl;

    private String prompt;

    private String lastFrameImageUrl;

    private String model;

    private Long duration;

    /** 宽高比，如 16:9、9:16、1:1 */
    private String ratio;

    /** 分辨率，如 480p、720p、1080p */
    private String resolution;

    private Boolean generateAudio;

    private Long seed;

    private Boolean watermark;

    private String callbackUrl;
}
