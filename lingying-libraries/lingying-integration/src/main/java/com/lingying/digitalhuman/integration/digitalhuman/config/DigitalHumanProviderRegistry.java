package com.lingying.digitalhuman.integration.digitalhuman.config;

import cn.hutool.core.util.StrUtil;
import com.lingying.digitalhuman.common.enums.DigitalHumanProviderCodeEnum;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.integration.digitalhuman.spi.DigitalHumanProvider;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 数字人域 Provider 注册表：按库表/MQ 中的 dh_provider_code 解析实现。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DigitalHumanProviderRegistry {

    private final DigitalHumanRoutingProperties routingProperties;
    private final List<DigitalHumanProvider> providers;

    private Map<String, DigitalHumanProvider> byCode;

    /** 启动时按 providerCode 索引所有 {@link DigitalHumanProvider} 实现。 */
    @PostConstruct
    void init() {
        byCode = providers.stream()
                .collect(Collectors.toMap(DigitalHumanProvider::providerCode, Function.identity(), (a, b) -> a));
        log.info(">>>> 数字人集成域已加载 available={}（yml 默认={}）",
                byCode.keySet(), routingProperties.getProvider());
    }

    /**
     * 按 dh_provider_code 解析实现，未命中时回退到已注册的第一个厂商。
     *
     * @param providerCode 库表/MQ 中的编码，blank 时用 yml 默认
     */
    public DigitalHumanProvider getProvider(String providerCode) {
        String code = resolveDhCode(providerCode);
        DigitalHumanProvider provider = byCode.get(code);
        if (provider != null) {
            return provider;
        }
        if (!byCode.isEmpty()) {
            DigitalHumanProvider fallback = byCode.values().iterator().next();
            log.warn(">>>> 数字人未找到 provider={}，回退到 {}", code, fallback.providerCode());
            return fallback;
        }
        throw BusinessException.error(
                "数字人服务未配置，请设置 integration.duix，provider=" + code);
    }

    /** 使用 yml 默认厂商。 */
    public DigitalHumanProvider getProvider() {
        return getProvider(null);
    }

    /** 解析最终厂商编码（枚举规范化）。 */
    private String resolveDhCode(String providerCode) {
        if (StrUtil.isNotBlank(providerCode)) {
            return DigitalHumanProviderCodeEnum.fromCode(providerCode).getCode();
        }
        if (StrUtil.isNotBlank(routingProperties.getProvider())) {
            return DigitalHumanProviderCodeEnum.fromCode(routingProperties.getProvider()).getCode();
        }
        return DigitalHumanProviderCodeEnum.defaultProvider().getCode();
    }
}
