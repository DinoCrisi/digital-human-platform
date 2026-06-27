package com.lingying.digitalhuman.taskqueue;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 任务队列模块配置属性。
 * <p>
 * 前缀：lingying.task-queue
 * </p>
 */
@Data
@ConfigurationProperties(prefix = "lingying.task-queue")
public class TaskQueueProperties {

    /**
     * 资源类型，可选值：TRIAL_COUNT（试用次数） | REAL_POINTS（真实点数）。
     */
    private String resourceType = "TRIAL_COUNT";

    /**
     * 文案（COPYWRITING）SSE 占坑过期时间（分钟）。
     * L2 兜底任务会释放超时占坑。
     */
    private int copywritingReservationMinutes = 15;
}
