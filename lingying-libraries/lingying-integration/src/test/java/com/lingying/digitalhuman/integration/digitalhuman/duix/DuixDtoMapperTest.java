package com.lingying.digitalhuman.integration.digitalhuman.duix;

import com.lingying.digitalhuman.integration.digitalhuman.dto.IntegrationResult;
import com.lingying.digitalhuman.integration.digitalhuman.dto.IntegrationTaskStatus;
import com.lingying.digitalhuman.integration.digitalhuman.dto.TaskStatusResult;
import com.lingying.digitalhuman.integration.duix.DuixAvatarSdk;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DuixDtoMapperTest {

    @Test
    void fromDuixTaskStatus_successEnvelopeWithoutInnerData_shouldBeUnknownNotFailed() {
        DuixAvatarSdk.ApiResponse<DuixAvatarSdk.TaskStatusPollData> resp = new DuixAvatarSdk.ApiResponse<>();
        resp.setCode(0);
        resp.setMessage("success");
        resp.setData(null);

        IntegrationResult<TaskStatusResult> mapped = DuixDtoMapper.fromDuixTaskStatus(resp);

        assertTrue(mapped.isSuccess());
        assertEquals(IntegrationTaskStatus.UNKNOWN, mapped.getData().getStatus());
        assertFalse(mapped.getData().getStatus().isFailed());
    }

    @Test
    void fromDuixTaskStatus_mapsDuixNumericStatusCodesExplicitly() {
        assertEquals(IntegrationTaskStatus.PROCESSING, mapStatus(0));
        assertEquals(IntegrationTaskStatus.PROCESSING, mapStatus(1));
        assertEquals(IntegrationTaskStatus.COMPLETED, mapStatus(2));
        assertEquals(IntegrationTaskStatus.FAILED, mapStatus(3));
        assertEquals(IntegrationTaskStatus.UNKNOWN, mapStatus(99));
    }

    @Test
    void fromDuixTaskStatus_mapsCompletedStringStatusFromLiveApi() {
        DuixAvatarSdk.TaskStatusPollData pollData = new DuixAvatarSdk.TaskStatusPollData();
        pollData.setStatus("completed");
        pollData.setProgress(100);
        pollData.setMsg("success");
        pollData.setVideoId("87ceb503-b68f-4424-a19e-bd346677db4c");
        pollData.setVideoUrl("http://example.com/video.mp4");

        DuixAvatarSdk.ApiResponse<DuixAvatarSdk.TaskStatusPollData> resp = new DuixAvatarSdk.ApiResponse<>();
        resp.setCode(0);
        resp.setMessage("success");
        resp.setData(pollData);

        IntegrationResult<TaskStatusResult> mapped = DuixDtoMapper.fromDuixTaskStatus(resp);

        assertEquals(IntegrationTaskStatus.COMPLETED, mapped.getData().getStatus());
        assertEquals(100, mapped.getData().getProgress());
        assertEquals("http://example.com/video.mp4", mapped.getData().getVideoUrl());
    }

    @Test
    void mapTaskStatus_supportsStringAliases() {
        assertEquals(IntegrationTaskStatus.COMPLETED, DuixDtoMapper.mapTaskStatus("completed"));
        assertEquals(IntegrationTaskStatus.PROCESSING, DuixDtoMapper.mapTaskStatus("processing"));
        assertEquals(IntegrationTaskStatus.FAILED, DuixDtoMapper.mapTaskStatus("failed"));
    }

    private static IntegrationTaskStatus mapStatus(int duixStatus) {
        DuixAvatarSdk.TaskStatusPollData pollData = new DuixAvatarSdk.TaskStatusPollData();
        pollData.setStatus(duixStatus);
        pollData.setProgress(10);
        pollData.setMsg("ok");

        DuixAvatarSdk.ApiResponse<DuixAvatarSdk.TaskStatusPollData> resp = new DuixAvatarSdk.ApiResponse<>();
        resp.setCode(0);
        resp.setMessage("success");
        resp.setData(pollData);

        return DuixDtoMapper.fromDuixTaskStatus(resp).getData().getStatus();
    }
}
