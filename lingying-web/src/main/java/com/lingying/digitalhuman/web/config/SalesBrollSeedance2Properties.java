package com.lingying.digitalhuman.web.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 销售创作台 · 空镜 Seedance 2.0 视频生成配置。
 */
@Data
@Component
@ConfigurationProperties(prefix = "sales.broll.seedance2")
public class SalesBrollSeedance2Properties {

    private Boolean enabled = false;

    private String apiKey = "";

    /**
     * 视频提交与轮询基址，例如 {@code https://ai.t8star.cn/v2/videos/generations}
     */
    private String baseUrl = "";

    private String model = "";

    /** 画幅比例，如 9:16 */
    private String videoRatio = "9:16";

    /** 单条空镜视频时长（秒），固定 4 秒 */
    private int videoDuration = 4;

    private static final int MAX_VIDEO_DURATION_SEC = 4;

    /** 提交 Seedance 时使用的时长（1~4 秒） */
    public int clampGenerationDurationSeconds(double requestedSec) {
        return getEffectiveVideoDurationSeconds();
    }

    public int getEffectiveVideoDurationSeconds() {
        return Math.min(MAX_VIDEO_DURATION_SEC, Math.max(1, videoDuration));
    }

    private int connectTimeoutMs = 30_000;

    private int readTimeoutMs = 120_000;

    /** 轮询间隔（毫秒） */
    private long pollIntervalMs = 10_000L;

    /** 单条空镜视频最长等待（毫秒） */
    private long pollMaxWaitMs = 600_000L;

    /** 空镜条数绝对上限（防止异常规划），0 表示不限制、由 LLM 根据口播内容决定 */
    private int maxBrollShotsPerBatch = 0;

    public boolean isConfigured() {
        if (!Boolean.TRUE.equals(enabled)) {
            return false;
        }
        if (apiKey == null || apiKey.isBlank() || model == null || model.isBlank()) {
            return false;
        }
        return baseUrl != null && !baseUrl.isBlank();
    }
}
