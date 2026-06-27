package com.lingying.digitalhuman.integration.volcengine.enums;

import lombok.Getter;

/**
 * 火山方舟内容生成任务状态（图生视频等异步任务）
 */
@Getter
public enum VolcContentTaskStatus {

    QUEUED("queued", "排队中"),
    RUNNING("running", "处理中"),
    SUCCEEDED("succeeded", "成功"),
    FAILED("failed", "失败"),
    CANCELLED("cancelled", "已取消"),
    UNKNOWN(null, "未知");

    private final String code;
    private final String description;

    VolcContentTaskStatus(String code, String description) {
        this.code = code;
        this.description = description;
    }

    public static VolcContentTaskStatus fromApiStatus(String status) {
        if (status == null || status.isBlank()) {
            return UNKNOWN;
        }
        String normalized = status.trim().toLowerCase();
        for (VolcContentTaskStatus value : values()) {
            if (value.code != null && value.code.equals(normalized)) {
                return value;
            }
        }
        return UNKNOWN;
    }

    public boolean isTerminal() {
        return this == SUCCEEDED || this == FAILED || this == CANCELLED;
    }

    public boolean isSuccess() {
        return this == SUCCEEDED;
    }
}
