package com.lingying.digitalhuman.integration.ai.dto;

/**
 * AI 异步内容生成任务状态（文生图/图生视频等，厂商无关）。
 */
public enum AiAsyncTaskStatus {

    QUEUED,
    RUNNING,
    SUCCEEDED,
    FAILED,
    CANCELLED,
    UNKNOWN;

    public boolean isTerminal() {
        return this == SUCCEEDED || this == FAILED || this == CANCELLED;
    }

    public boolean isSuccess() {
        return this == SUCCEEDED;
    }
}
