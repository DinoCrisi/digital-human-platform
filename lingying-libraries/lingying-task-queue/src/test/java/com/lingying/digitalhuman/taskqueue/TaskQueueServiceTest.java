package com.lingying.digitalhuman.taskqueue;

import com.lingying.digitalhuman.core.entity.SysTaskQueue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static com.lingying.digitalhuman.taskqueue.SysTaskQueueStatus.FAILED;

@ExtendWith(MockitoExtension.class)
class TaskQueueServiceTest {

    @Mock
    private SysTaskQueueMapper taskQueueMapper;
    @Mock
    private TaskResourceHandler resourceHandler;
    @Mock
    private RedissonClient redissonClient;
    @Mock
    private RLock lock;

    @InjectMocks
    private TaskQueueService taskQueueService;

    @Test
    void preDeductAndRecord_insertsRowAfterResourceDeduct() {
        when(resourceHandler.resourceType()).thenReturn("TRIAL_COUNT");

        taskQueueService.preDeductAndRecord(1L, "GEN_VIDEO_FAST", 100L, 1, "GEN_VIDEO_FAST");

        verify(resourceHandler).preDeduct(1L, "GEN_VIDEO_FAST", 1);
        ArgumentCaptor<SysTaskQueue> captor = ArgumentCaptor.forClass(SysTaskQueue.class);
        verify(taskQueueMapper).insert(captor.capture());
        SysTaskQueue row = captor.getValue();
        assertEquals(1, row.getCostPoints());
        assertEquals(TaskQueuePointSettled.PRE_DEDUCTED, row.getPointSettled());
        assertEquals("TRIAL_COUNT", row.getResourceType());
    }

    @Test
    void settleRefund_usesCostPointsFromRow() throws Exception {
        when(redissonClient.getLock(anyString())).thenReturn(lock);
        when(lock.tryLock(anyLong(), anyLong(), any())).thenReturn(true);
        when(lock.isHeldByCurrentThread()).thenReturn(true);

        SysTaskQueue row = new SysTaskQueue();
        row.setUserId(1L);
        row.setFeatureCode("GEN_VIDEO_FAST");
        row.setCostPoints(1);
        row.setPointSettled(TaskQueuePointSettled.PRE_DEDUCTED);
        when(taskQueueMapper.selectByTaskBiz("GEN_VIDEO_FAST", 100L)).thenReturn(row);
        when(taskQueueMapper.updatePointSettledCas(
                "GEN_VIDEO_FAST", 100L, TaskQueuePointSettled.PRE_DEDUCTED, TaskQueuePointSettled.REFUNDED, FAILED))
                .thenReturn(1);

        assertTrue(taskQueueService.settle("GEN_VIDEO_FAST", 100L, false));
        verify(resourceHandler).refund(1L, "GEN_VIDEO_FAST", 1);
    }

    @Test
    void settle_idempotentWhenAlreadySettled() throws Exception {
        when(redissonClient.getLock(anyString())).thenReturn(lock);
        when(lock.tryLock(anyLong(), anyLong(), any())).thenReturn(true);
        when(lock.isHeldByCurrentThread()).thenReturn(true);

        SysTaskQueue row = new SysTaskQueue();
        row.setPointSettled(TaskQueuePointSettled.REFUNDED);
        when(taskQueueMapper.selectByTaskBiz("GEN_VIDEO_FAST", 100L)).thenReturn(row);

        assertFalse(taskQueueService.settle("GEN_VIDEO_FAST", 100L, false));
        verify(resourceHandler, never()).refund(anyLong(), anyString(), anyInt());
    }
}
