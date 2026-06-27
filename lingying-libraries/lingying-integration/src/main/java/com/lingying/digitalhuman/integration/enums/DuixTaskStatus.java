package com.lingying.digitalhuman.integration.enums;

import lombok.Getter;

import java.util.Optional;

/**
 * Duix 回调/Webhook 中的任务状态字符串与业务状态码映射。
 */
@Getter
public enum DuixTaskStatus {

    /** Duix status=audio_processing */
    AUDIO_PROCESSING("audio_processing", 0, "音合合成-开始处理"),
    
    /** Duix status=video_processing */
    VIDEO_PROCESSING("video_processing", 0, "视频合成-开始处理"),

    /** Duix status=audio_completed（仅音频回调处理，视频回调忽略） */
    AUDIO_COMPLETED("audio_completed", 1, "音频合成-完成"),

    /** Duix status=video_completed */
    VIDEO_COMPLETED("video_completed", 1, "视频合成-完成"),

    /** Duix status=audio_failed */
    AUDIO_FAILED("audio_failed", 2, "音频合成-失败"),

    /** Duix status=video_failed */
    VIDEO_FAILED("video_failed", 2, "视频合成-失败");

    /** Duix API 原始状态字符串 */
    private final String duixTaskStatus;

    /** 落库业务状态码 */
    private final Integer bizStatus;

    /** 中文描述 */
    private final String description;

    DuixTaskStatus(String duixTaskStatus, Integer bizStatus, String description) {
        this.duixTaskStatus = duixTaskStatus;
        this.bizStatus = bizStatus;
        this.description = description;
    }

    /**
     * 查询方法：根据 status 字符串查询对应的枚举
     *
     * @param status 状态字符串 (如 "processing")
     * @return 对应的枚举实例
     * @throws IllegalArgumentException 如果传入的状态不存在
     */
    public static DuixTaskStatus fromStatus(String status) {
        for (DuixTaskStatus type : DuixTaskStatus.values()) {
            if (type.getDuixTaskStatus().equals(status)) {
                return type;
            }
        }
        throw new IllegalArgumentException("未知的状态码: " + status);
    }

    /**
     * 安全的查询方法：返回 Optional 避免空指针异常
     */
    public static Optional<DuixTaskStatus> fromStatusSafe(String status) {
        for (DuixTaskStatus type : DuixTaskStatus.values()) {
            if (type.getDuixTaskStatus().equals(status)) {
                return Optional.of(type);
            }
        }
        return Optional.empty();
    }

    /** 是否为视频类状态（含视频失败；不含纯音频进行中/完成）。 */
    public boolean isVideoStatus() {
        return this == VIDEO_PROCESSING || this == VIDEO_COMPLETED || this == VIDEO_FAILED;
    }

    /** 是否为音频类状态。 */
    public boolean isAudioStatus() {
        return this == AUDIO_PROCESSING || this == AUDIO_COMPLETED || this == AUDIO_FAILED;
    }

    /**
     * 视频生成回调需要处理的状态：开始、完成、失败（含视频失败或音频失败）。
     */
    public boolean isVideoCallbackHandled() {
        return this == VIDEO_PROCESSING
                || this == VIDEO_COMPLETED
                || this == VIDEO_FAILED
                || this == AUDIO_FAILED;
    }

    /**
     * 视频回调应忽略的状态（音频开始/完成会混在视频 webhook 中）。
     */
    public boolean isVideoCallbackIgnored() {
        return this == AUDIO_PROCESSING || this == AUDIO_COMPLETED;
    }

    /**
     * 音频合成回调需要处理的状态：完成、失败。
     */
    public boolean isAudioCallbackHandled() {
        return this == AUDIO_COMPLETED || this == AUDIO_FAILED;
    }

    public boolean isTerminalSuccess() {
        return this == VIDEO_COMPLETED || this == AUDIO_COMPLETED;
    }

    public boolean isTerminalFailure() {
        return this == VIDEO_FAILED || this == AUDIO_FAILED;
    }
}