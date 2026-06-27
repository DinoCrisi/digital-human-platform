package com.lingying.digitalhuman.schedule.consumer.video;

import com.lingying.digitalhuman.integration.digitalhuman.dto.IntegrationResult;
import com.lingying.digitalhuman.integration.digitalhuman.dto.IntegrationTaskStatus;
import com.lingying.digitalhuman.integration.digitalhuman.dto.TaskStatusResult;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VideoProjectDuixCompensateSupportTest {

    @Test
    void isAmbiguousPoll_whenMessageIsSuccess_shouldDeferFailure() {
        IntegrationResult<TaskStatusResult> resp = integrationResultWithStatus(
                IntegrationTaskStatus.FAILED, "success", true);

        assertTrue(VideoProjectDuixCompensateSupport.isAmbiguousPoll(resp));
        assertFalse(VideoProjectDuixCompensateSupport.shouldFailDuixPoll(resp, true, false));
    }

    @Test
    void isAmbiguousPoll_whenUnknownStatus_shouldDeferFailure() {
        IntegrationResult<TaskStatusResult> resp = integrationResultWithStatus(
                IntegrationTaskStatus.UNKNOWN, "任务状态数据为空", true);

        assertTrue(VideoProjectDuixCompensateSupport.isAmbiguousPoll(resp));
        assertFalse(VideoProjectDuixCompensateSupport.shouldFailDuixPoll(resp, true, false));
    }

    @Test
    void shouldFail_whenGenuineFailedAndNotAmbiguous() {
        IntegrationResult<TaskStatusResult> resp = integrationResultWithStatus(
                IntegrationTaskStatus.FAILED, "tts_failed: timeout", true);

        assertFalse(VideoProjectDuixCompensateSupport.isAmbiguousPoll(resp));
        assertTrue(VideoProjectDuixCompensateSupport.shouldFailDuixPoll(resp, true, false));
    }

    @Test
    void isAmbiguousPoll_whenCompletedWithSuccessEnvelope_shouldAllowRecovery() {
        IntegrationResult<TaskStatusResult> resp = integrationResultWithStatus(
                IntegrationTaskStatus.COMPLETED, "ok", true);
        resp.setMessage("success");

        assertFalse(VideoProjectDuixCompensateSupport.isAmbiguousPoll(resp));
    }

    @Test
    void shouldFailOnHardTimeout_whenStillProcessing() {
        IntegrationResult<TaskStatusResult> resp = integrationResultWithStatus(
                IntegrationTaskStatus.PROCESSING, "处理中", true);

        assertFalse(VideoProjectDuixCompensateSupport.shouldFailDuixPoll(resp, true, false));
        assertTrue(VideoProjectDuixCompensateSupport.shouldFailDuixPoll(resp, true, true));
    }

    private static IntegrationResult<TaskStatusResult> integrationResultWithStatus(
            IntegrationTaskStatus status, String message, boolean successCode) {
        IntegrationResult<TaskStatusResult> result = new IntegrationResult<>();
        result.setCode(successCode ? 0 : 500);
        result.setMessage(message);
        result.setData(TaskStatusResult.builder()
                .status(status)
                .message(message)
                .progress(10)
                .build());
        return result;
    }
}
