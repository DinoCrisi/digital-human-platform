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
        DuixAvatarSdk.ApiResponse<DuixAvatarSdk.TaskStatusWrapper> resp = new DuixAvatarSdk.ApiResponse<>();
        resp.setCode(0);
        resp.setMessage("success");
        resp.setData(null);

        IntegrationResult<TaskStatusResult> mapped = DuixDtoMapper.fromDuixTaskStatus(resp);

        assertTrue(mapped.isSuccess());
        assertEquals(IntegrationTaskStatus.UNKNOWN, mapped.getData().getStatus());
        assertFalse(mapped.getData().getStatus().isFailed());
    }

    @Test
    void fromDuixTaskStatus_mapsDuixStatusCodesExplicitly() {
        assertEquals(IntegrationTaskStatus.PROCESSING, mapStatus(0));
        assertEquals(IntegrationTaskStatus.PROCESSING, mapStatus(1));
        assertEquals(IntegrationTaskStatus.COMPLETED, mapStatus(2));
        assertEquals(IntegrationTaskStatus.FAILED, mapStatus(3));
        assertEquals(IntegrationTaskStatus.UNKNOWN, mapStatus(99));
    }

    private static IntegrationTaskStatus mapStatus(int duixStatus) {
        DuixAvatarSdk.TaskStatus inner = new DuixAvatarSdk.TaskStatus();
        inner.setStatus(duixStatus);
        inner.setProgress(10);
        inner.setMsg("ok");

        DuixAvatarSdk.TaskStatusWrapper wrapper = new DuixAvatarSdk.TaskStatusWrapper();
        wrapper.setData(inner);

        DuixAvatarSdk.ApiResponse<DuixAvatarSdk.TaskStatusWrapper> resp = new DuixAvatarSdk.ApiResponse<>();
        resp.setCode(0);
        resp.setMessage("success");
        resp.setData(wrapper);

        return DuixDtoMapper.fromDuixTaskStatus(resp).getData().getStatus();
    }
}
