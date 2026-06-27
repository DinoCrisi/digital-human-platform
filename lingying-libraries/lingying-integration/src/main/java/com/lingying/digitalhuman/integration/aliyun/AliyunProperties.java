package com.lingying.digitalhuman.integration.aliyun;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * 阿里云服务统一配置类
 * 自动绑定 application.yml 中以 "aliyun" 开头的配置项
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "aliyun")
public class AliyunProperties {

    /**
     * 阿里云 AccessKey ID (全局共用)
     */
    private String accessKeyId;

    /**
     * 阿里云 AccessKey Secret (全局共用)
     */
    private String accessKeySecret;

    /**
     * OSS 相关配置
     */
    private Oss oss = new Oss();

    /**
     * 语音识别(ASR)相关配置
     */
    private Asr asr = new Asr();

    /** OSS 存储桶配置。 */
    @Data
    public static class Oss {

        /** OSS 地域 Endpoint */
        private String endpoint;

        /** Bucket 名称 */
        private String bucketName;
    }

    /** 智能语音交互（ASR）配置。 */
    @Data
    public static class Asr {

        /** 语音识别 AppKey */
        private String appKey;
    }
}