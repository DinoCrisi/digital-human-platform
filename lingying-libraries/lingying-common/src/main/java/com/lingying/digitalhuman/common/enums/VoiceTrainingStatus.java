package com.lingying.digitalhuman.common.enums;

import lombok.Getter;

/**
 * 音色训练状态
 * @since: 2026/5/14
 */
@Getter
public enum VoiceTrainingStatus {
    /**
     * 训练中
     */
    TRAINING(0, "训练中"),

    /**
     * 训练成功
     */
    SUCCESS(1, "训练成功"),

    /**
     * 训练失败
     */
    FAILURE(2, "训练失败");

    private final int code;
    private final String description;

    VoiceTrainingStatus(int code, String description) {
        this.code = code;
        this.description = description;
    }

    public int getCode() {
        return code;
    }

    public String getDescription() {
        return description;
    }

    /**
     * 根据状态码获取对应的枚举对象
     * @param code 状态码
     * @return TrainingStatus
     */
    public static VoiceTrainingStatus fromCode(int code) {
        for (VoiceTrainingStatus status : VoiceTrainingStatus.values()) {
            if (status.getCode() == code) {
                return status;
            }
        }
        throw new IllegalArgumentException("未知的训练状态码: " + code);
    }

    @Override
    public String toString() {
        return "TrainingStatus{" +
                "code=" + code +
                ", description='" + description + '\'' +
                '}';
    }
}