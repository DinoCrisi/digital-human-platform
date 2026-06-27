package com.lingying.digitalhuman.tmpfeaturelimit;

public interface TmpFeatureLimitOperations {

    /**
     * 确保 userId + featureCode 的记录存在（不存在则创建 used=0，max=defaultMaxLimit）。
     * 必须是幂等的，允许并发重复调用。
     */
    void ensureRecord(Long userId, String featureCode);

    /**
     * 是否仍有可用次数（只读检查，不扣次）。
     */
    boolean hasRemaining(Long userId, String featureCode);

    /**
     * 原子扣次：成功返回 true；次数不足返回 false。
     */
    boolean tryConsumeOnce(Long userId, String featureCode);

    /**
     * 返还 1 次（任务失败）；used_count &gt; 0 时才减。
     */
    void refundOne(Long userId, String featureCode);
}

