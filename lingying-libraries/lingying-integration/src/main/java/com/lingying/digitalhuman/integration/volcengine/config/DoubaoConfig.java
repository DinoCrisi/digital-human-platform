package com.lingying.digitalhuman.integration.volcengine.config;

import com.volcengine.ark.runtime.service.ArkService;
import okhttp3.ConnectionPool;
import okhttp3.Dispatcher;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * 火山方舟 Ark SDK 客户端：供 {@link VolcArkService} 注入。
 */
@Configuration
@ConditionalOnProperty(prefix = "integration.doubao", name = "api-key")
public class DoubaoConfig {

    @Bean
    public ArkService arkService(DoubaoProperties properties) {
        ConnectionPool connectionPool = new ConnectionPool(5, 1, TimeUnit.SECONDS);
        Dispatcher dispatcher = new Dispatcher();

        return ArkService.builder()
                .apiKey(properties.getApiKey())
                .baseUrl(properties.getBaseUrl())
                .timeout(Duration.ofSeconds(resolveArkTimeoutSeconds(properties)))
                .connectionPool(connectionPool)
                .dispatcher(dispatcher)
                .build();
    }

    private static int resolveArkTimeoutSeconds(DoubaoProperties properties) {
        int timeout = properties.getTimeout() != null ? properties.getTimeout() : 60;
        int videoTimeout = properties.getVideoTimeout() != null ? properties.getVideoTimeout() : 300;
        int copyPolishTimeout = properties.getCopyPolishTimeout() != null ? properties.getCopyPolishTimeout() : 300;
        int copywritingTimeout = properties.getCopywritingTimeout() != null ? properties.getCopywritingTimeout() : 300;
        return Math.max(timeout, Math.max(videoTimeout, Math.max(copyPolishTimeout, copywritingTimeout)));
    }
}
