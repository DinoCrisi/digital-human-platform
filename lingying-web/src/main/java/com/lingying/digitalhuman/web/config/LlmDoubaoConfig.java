package com.lingying.digitalhuman.web.config;

import com.volcengine.ark.runtime.service.ArkService;
import okhttp3.ConnectionPool;
import okhttp3.Dispatcher;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * 销售创作台推荐/聊天 LLM（llm.doubao）专用 Ark 客户端，用于流式 Chat Completions。
 */
@Configuration
@ConditionalOnProperty(prefix = "llm.doubao", name = "api-key")
public class LlmDoubaoConfig {

    @Bean("llmArkService")
    public ArkService llmArkService(
            @Value("${llm.doubao.api-key}") String apiKey,
            @Value("${llm.doubao.endpoint:https://ark.cn-beijing.volces.com/api/v3/chat/completions}") String endpoint) {
        String baseUrl = endpoint;
        int idx = baseUrl.indexOf("/chat/completions");
        if (idx > 0) {
            baseUrl = baseUrl.substring(0, idx);
        }

        ConnectionPool connectionPool = new ConnectionPool(5, 1, TimeUnit.SECONDS);
        Dispatcher dispatcher = new Dispatcher();
        return ArkService.builder()
                .apiKey(apiKey)
                .baseUrl(baseUrl)
                .timeout(Duration.ofSeconds(300))
                .connectionPool(connectionPool)
                .dispatcher(dispatcher)
                .build();
    }
}
