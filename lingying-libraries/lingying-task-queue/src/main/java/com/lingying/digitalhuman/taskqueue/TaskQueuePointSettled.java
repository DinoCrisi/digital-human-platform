package com.lingying.digitalhuman.taskqueue;

/**
 * 任务表（t_sys_task_queue）point_settled 结算状态常量。
 * <ul>
 *   <li>0 - 预扣中（暂未消耗完毕）</li>
 *   <li>1 - 已确认（资源已真实消耗）</li>
 *   <li>2 - 已退款（资源已全部退还）</li>
 * </ul>
 */
public final class TaskQueuePointSettled {

    /** 预扣中（暂未消耗完毕） */
    public static final int PRE_DEDUCTED = 0;
    /** 已确认（资源已真实消耗） */
    public static final int CONFIRMED = 1;
    /** 已退款（资源已全部退还） */
    public static final int REFUNDED = 2;

    private TaskQueuePointSettled() {
    }
}
