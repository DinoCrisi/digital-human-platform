package com.lingying.digitalhuman.common.enums;

import cn.hutool.core.util.StrUtil;
import com.lingying.digitalhuman.common.exception.BusinessException;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ImageOptimizeResponseFormatEnum {

    B64_JSON("b64_json"),
    URL("url");

    private final String code;

    public static String normalize(String code) {
        if (StrUtil.isBlank(code)) {
            return B64_JSON.code;
        }
        String normalized = code.trim().toLowerCase();
        for (ImageOptimizeResponseFormatEnum value : values()) {
            if (value.code.equals(normalized)) {
                return value.code;
            }
        }
        throw BusinessException.error("responseFormat 参数不合法");
    }
}
