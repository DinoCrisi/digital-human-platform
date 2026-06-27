package com.lingying.digitalhuman.integration.duix;

import com.lingying.digitalhuman.integration.digitalhuman.duix.DuixDigitalHumanAdapter;
import com.lingying.digitalhuman.integration.digitalhuman.spi.DigitalHumanProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Duix 数字人 HTTP 客户端与 SPI 适配器注册。
 * <p>
 * 配置前缀：{@code integration.duix.api-url}、{@code integration.duix.api-key}。
 */
@Configuration
public class DuixConfig {

    /** Duix API 网关根地址 */
    @Value("${integration.duix.api-url:https://patterns-python-cool-jones.trycloudflare.com}")
    private String apiUrl;

    /** 请求头 X-API-Key */
    @Value("${integration.duix.api-key:duix-avatar-api-key-2026}")
    private String apiKey;

    /**
     * 底层 HTTP SDK。业务层请使用
     * {@link com.lingying.digitalhuman.integration.digitalhuman.facade.DigitalHumanIntegrationFacade}。
     */
    @Bean
    public DuixAvatarSdk duixAvatarSdk() {
        return new DuixAvatarSdk(apiUrl, apiKey);
    }

    /**
     * 与 {@link #duixAvatarSdk()} 同配置类注册，避免 {@code @ConditionalOnBean} 在组件扫描阶段
     * 早于 {@code @Bean} 执行而导致适配器未注册、Registry 注入空列表。
     */
    @Bean
    public DigitalHumanProvider duixDigitalHumanProvider(DuixAvatarSdk duixAvatarSdk) {
        return new DuixDigitalHumanAdapter(duixAvatarSdk);
    }
}
