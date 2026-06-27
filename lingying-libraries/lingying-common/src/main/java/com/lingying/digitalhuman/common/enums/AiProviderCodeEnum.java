package com.lingying.digitalhuman.common.enums;

import cn.hutool.core.util.StrUtil;
import com.lingying.digitalhuman.common.exception.BusinessException;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * AI 生成域第三方厂商编码（对应库表 ai_provider_code / provider_code）。
 */
@Getter
@RequiredArgsConstructor
public enum AiProviderCodeEnum {

    VOLC_ARK("volc-ark");

    private final String code;

    public static AiProviderCodeEnum fromCode(String code) {
        if (StrUtil.isBlank(code)) {
            return defaultProvider();
        }
        String normalized = code.trim().toLowerCase();
        for (AiProviderCodeEnum value : values()) {
            if (value.code.equals(normalized)) {
                return value;
            }
        }
        throw BusinessException.error("不支持的 AI 厂商: " + code);
    }

    public static AiProviderCodeEnum defaultProvider() {
        return VOLC_ARK;
    }
}
