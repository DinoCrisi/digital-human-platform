package com.lingying.digitalhuman.common.enums;

import cn.hutool.core.util.StrUtil;
import com.lingying.digitalhuman.common.exception.BusinessException;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ImageOptimizeQualityEnum {

    LOW("low"),
    MEDIUM("medium"),
    HIGH("high"),
    AUTO("auto");

    private final String code;

    public static String normalize(String code) {
        if (StrUtil.isBlank(code)) {
            return HIGH.code;
        }
        String normalized = code.trim().toLowerCase();
        for (ImageOptimizeQualityEnum value : values()) {
            if (value.code.equals(normalized)) {
                return value.code;
            }
        }
        throw BusinessException.error("quality 参数不合法");
    }
}
