package com.lingying.digitalhuman.common.enums;

import lombok.Getter;

/**
 * 视频合成装填
 * @since: 2026/5/14
 */
@Getter
public enum VideoProjectStatus {
    /**
     * 排队中
     */
    QUEUED(3, "排队中"),

    /**
     * 生成中
     */
    PROCESSING(0, "生成中"),

    /**
     * 成功
     */
    SUCCESS(1, "成功"),

    /**
     * 失败
     */
    FAILURE(2, "失败");

    private final int code;
    private final String description;

    VideoProjectStatus(int code, String description) {
        this.code = code;
        this.description = description;
    }

    /**
     * 根据状态码获取对应的枚举对象
     * @param code 状态码
     * @return VideoProjectStatus
     */
    public static VideoProjectStatus fromCode(int code) {
        for (VideoProjectStatus status : VideoProjectStatus.values()) {
            if (status.getCode() == code) {
                return status;
            }
        }
        throw new IllegalArgumentException("未知的状态码: " + code);
    }

    @Override
    public String toString() {
        return "VideoProjectStatus{" +
                "code=" + code +
                ", description='" + description + '\'' +
                '}';
    }
}