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

    private Boolean enabled = true;

    private String baseUrl = "https://api.openai.com";

    private String apiKey;

    private String model = "gpt-image-2";

    private Integer connectTimeoutMs = 5000;

    private Integer readTimeoutMs = 60000;

    private String defaultSize = "1024x1536";

    private String defaultQuality = "high";

    private String defaultResponseFormat = "b64_json";

    private Integer sourceMaxBytes = 10 * 1024 * 1024;

    /**
     * 允许抓取的源图 host 白名单；本 OSS bucket 虚拟域名始终允许。CDN/自定义域名需在此配置。
     */
    private List<String> allowSourceHosts = new ArrayList<>();

    /**
     * 是否允许解析 gpt-image 返回的 url 字段（默认 false，仅走 b64_json）。
     */
    private Boolean allowResultUrlFetch = false;

    /**
     * 允许抓取的结果图 host；未配置时回退为 base-url 的 host。
     */
    private List<String> allowResultHosts = new ArrayList<>();
}
