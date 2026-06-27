package com.lingying.digitalhuman.schedule.salescreative.config;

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

    /** 单条空镜默认时长（秒），实际按 anchor 长度在 2~3 秒间取值 */
    private int videoDuration = 3;

    private static final int MIN_VIDEO_DURATION_SEC = 2;
    private static final int MAX_VIDEO_DURATION_SEC = 3;

    /** 提交 Seedance 时使用的时长（2~3 秒，与规划 durationSec 对齐） */
    public int clampGenerationDurationSeconds(double requestedSec) {
        if (requestedSec <= 0) {
            return getEffectiveVideoDurationSeconds();
        }
        int sec = (int) Math.round(requestedSec);
        return Math.min(MAX_VIDEO_DURATION_SEC, Math.max(MIN_VIDEO_DURATION_SEC, sec));
    }

    public int getEffectiveVideoDurationSeconds() {
        return Math.min(MAX_VIDEO_DURATION_SEC, Math.max(MIN_VIDEO_DURATION_SEC, videoDuration));
    }

    private int connectTimeoutMs = 30_000;

    /** 单次 HTTP 读超时（提交与轮询共用，建议 ≥180000） */
    private int readTimeoutMs = 180_000;

    /** 轮询 GET 遇 Read timed out 等瞬态 IO 时，每轮最多重试次数 */
    private int pollIoMaxRetries = 5;

    /** 轮询 IO 重试间隔（毫秒） */
    private long pollIoRetryDelayMs = 3_000L;

    /** 同时调用 t8star 的最大并发（过大会导致大量 Read timed out） */
    private int maxConcurrentApiCalls = 2;

    /** 轮询间隔（毫秒） */
    private long pollIntervalMs = 10_000L;

    /** 单条空镜视频最长等待（毫秒），默认 60 分钟 */
    private long pollMaxWaitMs = 3_600_000L;

    /** 空镜逐条超时（毫秒）。作为 pollMaxWaitMs 之上的安全余量，必须 >= pollMaxWaitMs */
    private long perShotTimeoutMs = 4_200_000L;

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
