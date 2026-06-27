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
}
