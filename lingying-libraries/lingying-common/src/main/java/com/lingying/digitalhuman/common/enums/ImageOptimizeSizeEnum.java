package com.lingying.digitalhuman.common.enums;

import cn.hutool.core.util.StrUtil;
import com.lingying.digitalhuman.common.exception.BusinessException;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ImageOptimizeSizeEnum {

    SQUARE("1024x1024"),
    PORTRAIT("1024x1536"),
    LANDSCAPE("1536x1024"),
    AUTO("auto");

    private final String code;

    public static String normalize(String code) {
        if (StrUtil.isBlank(code)) {
            return PORTRAIT.code;
        }
        String normalized = code.trim().toLowerCase();
        for (ImageOptimizeSizeEnum value : values()) {
            if (value.code.equals(normalized)) {
                return value.code;
            }
        }
        throw BusinessException.error("size 参数不合法");
    }
}
