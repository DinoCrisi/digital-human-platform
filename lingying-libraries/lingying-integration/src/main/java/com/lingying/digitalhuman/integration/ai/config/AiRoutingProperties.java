package com.lingying.digitalhuman.integration.ai.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * AI 生成域路由：与数字人域 {@code integration.digital-human} 独立配置。
 */
@Data
@ConfigurationProperties(prefix = "integration.ai")
public class AiRoutingProperties {

    /**
     * 当前启用的 AI 厂商，如 volc-ark。
     */
    private String provider = com.lingying.digitalhuman.common.enums.AiProviderCodeEnum.VOLC_ARK.getCode();

    /** 解析为强类型枚举。 */
    public com.lingying.digitalhuman.common.enums.AiProviderCodeEnum resolvedProvider() {
        return com.lingying.digitalhuman.common.enums.AiProviderCodeEnum.fromCode(provider);
    }
}
