package com.lingying.digitalhuman.integration.digitalhuman.dto;

import lombok.Builder;
import lombok.Data;

/**
 * 异步任务轮询结果（厂商无关）。
 */
@Data
@Builder
public class TaskStatusResult {

    /** 归一化后的任务状态 */
    private IntegrationTaskStatus status;

    /** 进度百分比 0–100 */
    private int progress;

    /** 厂商错误或提示信息 */
    private String message;

    /** 轮询响应中的视频 ID（若有） */
    private String videoId;

    /** 轮询响应中的视频 URL（若有，completed 时常直接返回） */
    private String videoUrl;
}
