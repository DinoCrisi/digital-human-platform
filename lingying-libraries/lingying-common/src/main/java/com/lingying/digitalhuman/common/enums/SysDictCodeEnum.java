package com.lingying.digitalhuman.common.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 系统字典编码（t_sys_dict.dict_code）
 */
@Getter
@RequiredArgsConstructor
public enum SysDictCodeEnum {

    AGE_RANGE("age_range", "年龄范围"),
    PROFESSION("profession", "职业类型"),
    GENDER("gender", "性别"),
    ;

    private final String code;
    private final String label;

    public static SysDictCodeEnum fromCode(String code) {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("字典编码不能为空");
        }
        String normalized = code.trim();
        for (SysDictCodeEnum value : values()) {
            if (value.code.equals(normalized)) {
                return value;
            }
        }
        throw new IllegalArgumentException("不支持的系统字典编码: " + code);
    }
}
