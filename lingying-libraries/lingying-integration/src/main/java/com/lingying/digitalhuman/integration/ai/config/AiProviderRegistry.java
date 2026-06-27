package com.lingying.digitalhuman.integration.ai.config;

import cn.hutool.core.util.StrUtil;
import com.lingying.digitalhuman.common.enums.AiProviderCodeEnum;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.integration.ai.spi.AiChatProvider;
import com.lingying.digitalhuman.integration.ai.spi.AiImageToVideoProvider;
import com.lingying.digitalhuman.integration.ai.spi.AiTextToImageProvider;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * AI 生成域 Provider 注册表：按库表/MQ 中的 provider code 解析实现。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AiProviderRegistry {

    private final AiRoutingProperties routingProperties;
    private final List<AiChatProvider> chatProviders;
    private final List<AiTextToImageProvider> textToImageProviders;
    private final List<AiImageToVideoProvider> imageToVideoProviders;

    private Map<String, AiChatProvider> chatByCode;
    private Map<String, AiTextToImageProvider> textToImageByCode;
    private Map<String, AiImageToVideoProvider> imageToVideoByCode;

    /** 启动时按 providerCode 分别索引对话、文生图、图生视频实现。 */
    @PostConstruct
    void init() {
        chatByCode = index(chatProviders, AiChatProvider::providerCode);
        textToImageByCode = index(textToImageProviders, AiTextToImageProvider::providerCode);
        imageToVideoByCode = index(imageToVideoProviders, AiImageToVideoProvider::providerCode);
        log.info(">>>> AI 集成域已加载 chat={}, t2i={}, i2v={}（yml 默认={}）",
                chatByCode.keySet(), textToImageByCode.keySet(), imageToVideoByCode.keySet(),
                routingProperties.getProvider());
    }

    /** 解析流式对话 Provider。 */
    public AiChatProvider getChatProvider(String providerCode) {
        return resolve(chatByCode, "流式对话", resolveAiCode(providerCode));
    }

    /** 解析文生图 Provider。 */
    public AiTextToImageProvider getTextToImageProvider(String providerCode) {
        return resolve(textToImageByCode, "文生图", resolveAiCode(providerCode));
    }

    /** 解析图生视频 Provider。 */
    public AiImageToVideoProvider getImageToVideoProvider(String providerCode) {
        return resolve(imageToVideoByCode, "图生视频", resolveAiCode(providerCode));
    }

    public AiChatProvider getChatProvider() {
        return getChatProvider(null);
    }

    public AiTextToImageProvider getTextToImageProvider() {
        return getTextToImageProvider(null);
    }

    public AiImageToVideoProvider getImageToVideoProvider() {
        return getImageToVideoProvider(null);
    }

    /** 是否至少注册了一个对话实现。 */
    public boolean isChatAvailable() {
        return !chatByCode.isEmpty();
    }

    private String resolveAiCode(String providerCode) {
        if (StrUtil.isNotBlank(providerCode)) {
            return AiProviderCodeEnum.fromCode(providerCode).getCode();
        }
        if (StrUtil.isNotBlank(routingProperties.getProvider())) {
            return AiProviderCodeEnum.fromCode(routingProperties.getProvider()).getCode();
        }
        return AiProviderCodeEnum.defaultProvider().getCode();
    }

    private <T> T resolve(Map<String, T> map, String capabilityLabel, String code) {
        T provider = map.get(code);
        if (provider != null) {
            return provider;
        }
        if (!map.isEmpty()) {
            T fallback = map.values().iterator().next();
            log.warn(">>>> AI 能力 [{}] 未找到 provider={}，回退到 {}", capabilityLabel, code, fallback);
            return fallback;
        }
        throw BusinessException.error(
                "AI " + capabilityLabel + " 未配置，请设置 integration.doubao.api-key，provider=" + code);
    }

    private static <T> Map<String, T> index(List<T> providers, Function<T, String> codeFn) {
        return providers.stream().collect(Collectors.toMap(codeFn, Function.identity(), (a, b) -> a));
    }
}
