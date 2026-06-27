package com.lingying.digitalhuman.taskqueue;

/**
 * 任务表（t_sys_task_queue）task_type 任务类型常量。
 * <p>首批常量与 TmpFeatureCodeEnum 对齐。</p>
 */
public final class TaskQueueTypes {

    /** 快速视频生成 */
    public static final String GEN_VIDEO_FAST = "GEN_VIDEO_FAST";
    /** 普通视频生成 */
    public static final String GEN_VIDEO_NORMAL = "GEN_VIDEO_NORMAL";
    /** 视频数字人生成 */
    public static final String VIDEO_GEN_DH = "VIDEO_GEN_DH";
    /** 文本数字人生成 */
    public static final String TEXT_GEN_DH = "TEXT_GEN_DH";
    /** 图片数字人生成 */
    public static final String IMG_GEN_DH = "IMG_GEN_DH";
    /** 文本生成图片 */
    public static final String TEXT_GEN_IMAGE = "TEXT_GEN_IMAGE";
    /** 图片优化 */
    public static final String IMG_OPTIMIZE = "IMG_OPTIMIZE";
    /** 合成视频 */
    public static final String COMPOSE_VIDEO = "COMPOSE_VIDEO";
    /** 文案生成 */
    public static final String COPYWRITING = "COPYWRITING";

    private TaskQueueTypes() {
    }
}
