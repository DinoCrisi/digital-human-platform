package com.lingying.digitalhuman.common.enums;

import lombok.Getter;

/**
 * 数字人状态
 * @since: 2026/5/14
 */
@Getter
public enum DigitalHumanStatus {
    /**
     * 生成中
     */
    PROCESSING(0, "生成中"),

    /**
     * 生成成功
     */
    SUCCESS(1, "生成成功"),

    /**
     * 生成失败
     */
    FAILURE(2, "生成失败"),

    /**
     * 授权失败
     */
    AUTH_FAILURE(3, "授权失败");

    private final int code;
    private final String description;

    DigitalHumanStatus(int code, String description) {
        this.code = code;
        this.description = description;
    }

    /**
     * 根据状态码获取对应的枚举对象
     * @param code 状态码
     * @return GenerationStatus
     */
    public static DigitalHumanStatus fromCode(int code) {
        for (DigitalHumanStatus status : DigitalHumanStatus.values()) {
            if (status.getCode() == code) {
                return status;
            }
        }
        throw new IllegalArgumentException("未知的生成状态码: " + code);
    }

    @Override
    public String toString() {
        return "GenerationStatus{" +
                "code=" + code +
                ", description='" + description + '\'' +
                '}';
    }
}