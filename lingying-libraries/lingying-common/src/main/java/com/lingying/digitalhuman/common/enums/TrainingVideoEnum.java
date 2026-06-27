package com.lingying.digitalhuman.common.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 训练视频状态枚举
 *
 * @since: 2026/4/30
 */
@Getter
@AllArgsConstructor
public enum TrainingVideoEnum {

    /**
     * 未授权
     */
    UNAUTHORIZED(0, "未授权"),

    /**
     * 授权中
     */
    AUTHORIZING(1, "授权中"),

    /**
     * 授权成功
     */
    AUTH_SUCCESS(2, "授权成功"),

    /**
     * 授权失败
     */
    AUTH_FAILED(3, "授权失败");

    public final Integer code;
    public final String description;

    /**
     * 根据 code 获取对应枚举
     */
    public static TrainingVideoEnum getByCode(Integer code) {
        for (TrainingVideoEnum value : TrainingVideoEnum.values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return null;
    }
}