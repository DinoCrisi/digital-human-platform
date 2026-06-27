package com.lingying.digitalhuman.integration.digitalhuman.dto;

import lombok.Builder;
import lombok.Data;

/**
 * 异步任务提交结果（厂商无关）。
 */
@Data
@Builder
public class SubmitTaskResult {

    /** 第三方资源 ID（如 Duix video_id / audio_id） */
    private String taskId;

    /** 第三方任务编码，用于轮询状态 */
    private String taskCode;

    /** 厂商返回的原始状态字符串 */
    private String status;
}
