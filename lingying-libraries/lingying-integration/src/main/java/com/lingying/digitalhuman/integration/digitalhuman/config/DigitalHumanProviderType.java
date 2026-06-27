package com.lingying.digitalhuman.integration.digitalhuman.config;

import cn.hutool.core.util.StrUtil;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 数字人域（训练、口播合成、视频生成）可切换的厂商编码。
 */
@Getter
@RequiredArgsConstructor
public enum DigitalHumanProviderType {

    /** Duix.Avatar 数字人 */
    DUIX("duix");

    /** 配置与库表使用的厂商编码 */
    private final String code;

    /**
     * 按编码解析，空值回退 DUIX。
     *
     * @throws IllegalArgumentException 未知编码
     */
    public static DigitalHumanProviderType fromCode(String code) {
        if (StrUtil.isBlank(code)) {
            return DUIX;
        }
        String normalized = code.trim().toLowerCase();
        for (DigitalHumanProviderType type : values()) {
            if (type.code.equals(normalized)) {
                return type;
            }
        }
        throw new IllegalArgumentException("不支持的数字人厂商: " + code + "，可选: duix");
    }
}
