package com.lingying.digitalhuman.integration.utils;

/**
 * 口播/成片视频生成耗时与超时阈值的悲观估算（用于 MQ 消费超时、Redis 锁 TTL）。
 */
public class VideoEstimationUtils {

    /**
     * 基础固定开销（秒）：模型冷启动、初始化、资源调度
     * 调高此值可以解决短视频生成时预估过短的问题
     */
    private static final int PESSIMISTIC_BASE_OVERHEAD = 20;

    /**
     * 悲观生成系数：1秒视频预留多少秒生成时间
     */
    private static final double PESSIMISTIC_RATIO = 3.0;

    /**
     * 计算视频预估生成时间（悲观版）
     */
    public static long estimateGenerationTime(int videoDurationSeconds) {
        if (videoDurationSeconds <= 0) return PESSIMISTIC_BASE_OVERHEAD;

        double estimated;
        if (videoDurationSeconds < 30) {
            // 针对短视频：系数进一步拉高，因为固定开销占比极大
            estimated = (videoDurationSeconds * 2.5) + PESSIMISTIC_BASE_OVERHEAD;
        } else {
            // 针对常规视频
            estimated = (videoDurationSeconds * PESSIMISTIC_RATIO) + PESSIMISTIC_BASE_OVERHEAD;
        }

        return Math.round(estimated);
    }

    /**
     * 建议的任务超时阈值（用于 Redis 锁或 MQ 消费限制）
     * 在悲观预估的基础上再加 30s 兜底
     */
    public static long getTimeoutThreshold(int videoDurationSeconds) {
        return estimateGenerationTime(videoDurationSeconds) + 30;
    }

    public static void main(String[] args) {
        int[] testDurations = {25, 49, 120};
        for (int d : testDurations) {
            System.out.printf("视频时长: %ds | 预估耗时: %ds | 超时阈值: %ds%n",
                    d, estimateGenerationTime(d), getTimeoutThreshold(d));
        }
    }
}