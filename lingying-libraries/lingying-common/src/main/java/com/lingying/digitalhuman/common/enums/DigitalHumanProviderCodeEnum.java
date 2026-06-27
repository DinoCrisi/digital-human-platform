package com.lingying.digitalhuman.common.enums;

import cn.hutool.core.util.StrUtil;
import com.lingying.digitalhuman.common.exception.BusinessException;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 数字人域第三方厂商编码（对应库表 dh_provider_code）。
 */
@Getter
@RequiredArgsConstructor
public enum DigitalHumanProviderCodeEnum {

    DUIX("duix");

    private final String code;

    public static DigitalHumanProviderCodeEnum fromCode(String code) {
        if (StrUtil.isBlank(code)) {
            return defaultProvider();
        }
        String normalized = code.trim().toLowerCase();
        for (DigitalHumanProviderCodeEnum value : values()) {
            if (value.code.equals(normalized)) {
                return value;
            }
        }
        throw BusinessException.error("不支持的数字人厂商: " + code);
    }

    public static DigitalHumanProviderCodeEnum defaultProvider() {
        return DUIX;
    }
}
