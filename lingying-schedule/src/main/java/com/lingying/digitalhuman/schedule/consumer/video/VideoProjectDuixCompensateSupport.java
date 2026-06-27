package com.lingying.digitalhuman.schedule.consumer.video;

import cn.hutool.core.util.StrUtil;
import com.lingying.digitalhuman.integration.digitalhuman.dto.IntegrationResult;
import com.lingying.digitalhuman.integration.digitalhuman.dto.IntegrationTaskStatus;
import com.lingying.digitalhuman.integration.digitalhuman.dto.TaskStatusResult;

/**
 * 视频作品 Duix 生视频补偿判定（纯逻辑，便于单测）。
 */
public final class VideoProjectDuixCompensateSupport {

    private VideoProjectDuixCompensateSupport() {
    }

    /**
     * 轮询结果是否含糊、不可据此判失败。
     */
    public static boolean isAmbiguousPoll(IntegrationResult<TaskStatusResult> statusResp) {
        if (statusResp == null || statusResp.getData() == null) {
            return true;
        }
        TaskStatusResult taskStatus = statusResp.getData();
        IntegrationTaskStatus status = taskStatus.getStatus();
        if (status != null && status.isCompleted()) {
            return false;
        }
        if (status == null || status.isUnknown()) {
            return true;
        }
        if (!statusResp.isSuccess() && !status.isFailed()) {
            return true;
        }
        return isAmbiguousSuccessMessage(taskStatus.getMessage())
                || isAmbiguousSuccessMessage(statusResp.getMessage());
    }

    /**
     * 是否应将 Duix 生视频任务标记为失败。
     *
     * @param hardExpired 是否已超过 Duix 等待硬超时
     */
    public static boolean shouldFailDuixPoll(IntegrationResult<TaskStatusResult> statusResp,
                                             boolean duixWaitActive,
                                             boolean hardExpired) {
        if (statusResp == null || statusResp.getData() == null) {
            return hardExpired;
        }
        if (isAmbiguousPoll(statusResp)) {
            return false;
        }
        IntegrationTaskStatus status = statusResp.getData().getStatus();
        if (status != null && status.isFailed()) {
            return true;
        }
        if (status != null && status.isProcessing()) {
            return hardExpired;
        }
        return duixWaitActive && hardExpired;
    }

    static boolean isAmbiguousSuccessMessage(String message) {
        return StrUtil.isNotBlank(message) && "success".equalsIgnoreCase(message.trim());
    }
}
