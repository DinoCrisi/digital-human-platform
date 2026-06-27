package com.lingying.digitalhuman.integration.volcengine.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * gpt-image-2 图片编辑配置。
 */
@Data
@Component
@ConfigurationProperties(prefix = "integration.gpt-image")
public class GptImageProperties {

    /** 10 分钟（毫秒），用于 HTTP 读超时与异步轮询总时长 */
    public static final long TEN_MINUTES_MS = 600_000L;

    private Boolean enabled = true;

    /**
     * 网关域名（不含 /v1/images/... 路径；POST/GET 后缀由代码拼接）。
     */
    private String baseUrl = "https://ai.t8star.cn";

    private String apiKey;

    private String model = "gpt-image-2";

    /** 建连超时（秒级），与读/轮询 10 分钟区分 */
    private Integer connectTimeoutMs = 120_000;

    /** 提交任务 POST 读超时，10 分钟（大包 data URI 上传可能较慢） */
    private Integer readTimeoutMs = (int) TEN_MINUTES_MS;

    private Long pollIntervalMs = 3000L;

    /** 异步任务轮询总超时，10 分钟 */
    private Long pollMaxWaitMs = TEN_MINUTES_MS;

    /** 单次轮询 GET 读超时（秒级接口，避免一次 hang 占满总时长） */
    private Integer pollReadTimeoutMs = 60_000;

    /** 提交/轮询 HTTP 瞬时网络错误最大重试次数 */
    private Integer maxNetworkRetries = 5;

    private String defaultSize = "1024x1536";

    private String defaultQuality = "high";

    private String defaultResponseFormat = "b64_json";

    private String defaultOptimizePrompt = "提升清晰度，修复模糊与噪点，保持人脸五官与发型一致，背景简洁干净";

    private Integer sourceMaxBytes = 10 * 1024 * 1024;

    /**
     * 允许抓取的源图 host 白名单；本 OSS bucket 虚拟域名始终允许。CDN/自定义域名需在此配置。
     */
    private List<String> allowSourceHosts = new ArrayList<>();

    /**
     * 是否允许解析 gpt-image 返回的 url 字段（异步接口通常返回 url，默认 true）。
     */
    private Boolean allowResultUrlFetch = true;

    /**
     * 允许抓取的结果图 host；未配置时回退为 base-url 的 host。
     */
    private List<String> allowResultHosts = new ArrayList<>();
}
