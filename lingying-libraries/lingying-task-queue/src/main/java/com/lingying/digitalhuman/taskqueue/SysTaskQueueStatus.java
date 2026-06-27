package com.lingying.digitalhuman.taskqueue;

/**
 * 任务表（t_sys_task_queue）status 状态常量。
 * <ul>
 *   <li>0 - 排队中</li>
 *   <li>1 - 处理中</li>
 *   <li>2 - 成功</li>
 *   <li>3 - 失败</li>
 * </ul>
 */
public final class SysTaskQueueStatus {

    /** 排队中 */
    public static final int QUEUED = 0;
    /** 处理中 */
    public static final int PROCESSING = 1;
    /** 成功 */
    public static final int SUCCESS = 2;
    /** 失败 */
    public static final int FAILED = 3;

    private SysTaskQueueStatus() {
    }
}
