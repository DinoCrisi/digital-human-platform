package com.lingying.digitalhuman.common.constants;

/**
 * 分布式锁key常量
 *
 * @since: 2026/5/6
 */
public final class LockKeyConstants {

    /**
     * 消息补偿任务分布式锁key
     **/
    public static final String MQ_COMPENSATION_JOB = "lingying:lock:mq:compensation";

    /**
     * 新增训练视频文件夹
     **/
    public static final String ADD_FOLDER = "lingying:folder:name:%s:%s";

    /**
     * 初始化用户默认训练视频文件夹（快速创作 v2 / 兜底）
     **/
    public static final String DEFAULT_TRAINING_FOLDER_INIT = "lingying:folder:default-init:%s";

    /**
     * 更新训练视频文件夹
     **/
    public static final String UPDATE_FOLDER = "lingying:folder:name:%s:%s";

    /**
     * 音色相关操作共用一个分布式锁
     **/
    public static final String VOICE_OPERATOR = "lingying:voice:%s";

    /**
     * 数字人生成补偿任务（按数字人 ID）
     */
    public static final String DH_GEN_COMPENSATE = "lingying:lock:dh-gen-compensate:%s";

    /**
     * 视频作品卡住补偿（按作品 ID）
     */
    public static final String VIDEO_PROJECT_COMPENSATE = "lingying:lock:video-project-compensate:%s";

    /**
     * 训练视频长时间未训练补偿（按训练视频 ID）
     */
    public static final String TRAINING_VIDEO_COMPENSATE = "lingying:lock:training-video-compensate:%s";

    /**
     * task_queue settle / rechargeForRetry（按 taskType + bizId）
     */
    public static final String TASK_QUEUE_SETTLE = "lingying:lock:task-queue-settle:%s:%s";

    /**
     * 失败未返还补偿 Job 单实例扫批
     */
    public static final String TASK_QUEUE_REFUND_JOB = "lingying:lock:task-queue-refund-job";
}
