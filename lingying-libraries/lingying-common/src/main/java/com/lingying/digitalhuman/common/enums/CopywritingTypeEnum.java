package com.lingying.digitalhuman.common.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 文案创作类型
 */
@Getter
@RequiredArgsConstructor
public enum CopywritingTypeEnum {

    AI_CREATION(1, "AI文案创作"),
    VIRAL_IMITATION(2, "爆款文案仿写"),
    ;

    private final int code;
    private final String label;

    public static CopywritingTypeEnum fromCode(Integer code) {
        if (code == null) {
            throw new IllegalArgumentException("文案创作类型不能为空");
        }
        for (CopywritingTypeEnum value : values()) {
            if (value.code == code) {
                return value;
            }
        }
        throw new IllegalArgumentException("不支持的文案创作类型: " + code);
    }
}
