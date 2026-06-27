package com.lingying.digitalhuman.integration.digitalhuman.dto;

/**
 * 异步任务状态（厂商无关）。
 */
public enum IntegrationTaskStatus {

    /** 处理中 */
    PROCESSING,

    /** 已成功完成 */
    COMPLETED,

    /** 已失败 */
    FAILED,

    /** 状态未知（响应不完整或暂不可判定） */
    UNKNOWN;

    /**
     * 是否已完成（成功）。
     */
    public boolean isCompleted() {
        return this == COMPLETED;
    }

    /**
     * 是否已失败。
     */
    public boolean isFailed() {
        return this == FAILED;
    }

    /**
     * 是否仍在处理中。
     */
    public boolean isProcessing() {
        return this == PROCESSING;
    }

    /**
     * 是否状态不可判定。
     */
    public boolean isUnknown() {
        return this == UNKNOWN;
    }
}
