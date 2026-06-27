package com.lingying.digitalhuman.integration.ai.config;

import cn.hutool.core.util.StrUtil;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * AI 生成域（大模型对话、文生图、图生视频）可切换的厂商编码。
 */
@Getter
@RequiredArgsConstructor
public enum AiProviderType {

    /** 火山方舟（Ark + Seedream + Seedance） */
    VOLC_ARK("volc-ark");

    /** 配置与库表使用的厂商编码 */
    private final String code;

    /**
     * 按编码解析，空值回退 VOLC_ARK。
     */
    public static AiProviderType fromCode(String code) {
        if (StrUtil.isBlank(code)) {
            return VOLC_ARK;
        }
        String normalized = code.trim().toLowerCase();
        for (AiProviderType type : values()) {
            if (type.code.equals(normalized)) {
                return type;
            }
        }
        throw new IllegalArgumentException("不支持的 AI 厂商: " + code + "，可选: volc-ark");
    }
}
