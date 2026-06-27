package com.lingying.digitalhuman.taskqueue;

/**
 * 资源预扣 / 确认 / 返还策略接口。
 * <p>
 * 试用次数与真实点数各有不同的实现。
 * preDeduct 预占资源 -> confirmDeduct 确认消耗 / refund 退还预占。
 * </p>
 */
public interface TaskResourceHandler {

    /**
     * 预扣资源。
     *
     * @param userId      用户 ID
     * @param featureCode 功能编码
     * @param amount      预扣数量
     */
    void preDeduct(Long userId, String featureCode, int amount);

    /**
     * 确认扣除资源（任务成功时调用）。
     *
     * @param userId         用户 ID
     * @param featureCode    功能编码
     * @param reservedAmount 预扣数量
     * @param actualAmount   实际消耗数量
     */
    void confirmDeduct(Long userId, String featureCode, int reservedAmount, int actualAmount);

    /**
     * 退还预扣资源（任务失败时调用）。
     *
     * @param userId      用户 ID
     * @param featureCode 功能编码
     * @param amount      退还数量
     */
    void refund(Long userId, String featureCode, int amount);

    /**
     * 获取资源类型标识。
     *
     * @return 资源类型（如 TRIAL_COUNT / REAL_POINTS）
     */
    String resourceType();
}
