package com.lingying.digitalhuman.common.constants;

/**
 * MQ / Redis Topic 常量定义
 * * 统一命名规范：
 * 1. 变量名：[大业务域]_[细分模块]_[消息类型] (类型统一为 TASK 任务 / RESULT 结果)
 * 2. 变量值：xsb_wlj:[大业务域]:[细分模块]:[消息类型]
 */
public final class MqTopicConstants {

    // ==========================================
    // 1. 训练域 (Training) - 包含视频、音色及授权
    // ==========================================

    /**
     * 训练视频授权任务
     */
    public static final String TRAINING_VIDEO_LICENSE_TASK = "xsb_wlj:training:video-license:task";

    /**
     * 训练视频授权结果 (SSE推送)
     */
    public static final String TRAINING_VIDEO_LICENSE_RESULT = "xsb_wlj:training:video-license:result";

    /**
     * 训练视频任务
     */
    public static final String TRAINING_VIDEO_TASK = "xsb_wlj:training:video:task";

    /**
     * 训练视频结果
     */
    public static final String TRAINING_VIDEO_RESULT = "xsb_wlj:training:video:result";

    /**
     * 音色训练任务
     */
    public static final String TRAINING_VOICE_TASK = "xsb_wlj:training:voice:task";


    // ==========================================
    // 2. 音频域 (Audio)
    // ==========================================

    /**
     * 音频合成任务队列 (Stream)
     */
    public static final String AUDIO_SYNTHESIS_TASK = "xsb_wlj:audio:synthesis:task";

    /**
     * 音频合成结果广播 (Pub/Sub)
     */
    public static final String AUDIO_SYNTHESIS_RESULT = "xsb_wlj:audio:synthesis:result";


    // ==========================================
    // 3. 视频域 (Video)
    // ==========================================

    /**
     * 视频生成任务队列 - 常规创作 (Stream)
     */
    public static final String VIDEO_GENERATION_TASK = "xsb_wlj:video:generation:task";

    /**
     * 视频生成结果广播 - 常规创作 (Pub/Sub)
     */
    public static final String VIDEO_GENERATION_RESULT = "xsb_wlj:video:generation:result";

    /**
     * 快速创作 v2：登记「训练完成后需恢复」的作品上下文（Stream，由 schedule 落关联并等待训练结束消息）
     */
    public static final String FAST_VIDEO_V2_PENDING_REGISTER_TASK = "xsb_wlj:video:fast-v2:pending-register:task";

    /**
     * 快速创作 v2：训练视频训练结束（成功或失败）后的续跑触发（Stream）
     */
    public static final String FAST_VIDEO_V2_TRAINING_DONE_TASK = "xsb_wlj:video:fast-v2:training-done:task";

    /**
     * 视频生成任务队列 - 快速创作 (Stream)
     * 用于低延迟、轻量级的创作场景
     */
    public static final String VIDEO_FAST_GENERATION_TASK = "xsb_wlj:video:fast-generation:task";

    /**
     * 视频生成结果广播 - 快速创作 (Pub/Sub)
     */
    public static final String VIDEO_FAST_GENERATION_RESULT = "xsb_wlj:video:fast-generation:result";

    /**
     * 销售创作台一体化任务（空镜 + 图生数字人 + 口播 + 合成）
     */
    public static final String SALES_CREATIVE_VIDEO_TASK = "xsb_wlj:video:sales-creative:task";

    /**
     * 销售创作台：口播/空镜分支就绪后续跑（合成或提交口播）
     */
    public static final String SALES_CREATIVE_RESUME_TASK = "xsb_wlj:video:sales-creative:resume:task";

    /**
     * 视频生数字人任务
     */
    public static final String VIDEO_GEN_DH_TASK = "xsb_wlj:video:gen-dh:task";

    /**
     * 视频生数字人结果
     */
    public static final String VIDEO_GEN_DH_RESULT = "xsb_wlj:video:gen-dh:result";

    /**
     * 文字生数字人任务（图生视频 + Duix 训练）
     */
    public static final String TEXT_GEN_DH_TASK = "xsb_wlj:text:gen-dh:task";

    /**
     * 图生数字人任务（用户上传真人照片 → 图生视频 + Duix 训练）
     */
    public static final String IMG_GEN_DH_TASK = "xsb_wlj:image:gen-dh:task";

    /**
     * 文生图任务（异步生成）
     */
    public static final String TEXT_GEN_IMAGE_TASK = "xsb_wlj:image:text-gen:task";

    /**
     * 文生图结果广播（Pub/Sub，web 推送 SSE）
     */
    public static final String TEXT_GEN_IMAGE_RESULT = "xsb_wlj:image:text-gen:result";

    /**
     * 数字人使用次数累计
     **/
    public static final String DH_USAGE_TOPIC = "xsb_wlj:digital-human:usage";

    /**
     * Redis：快速创作 v2 待训练完成后恢复的项目（key 后缀为训练视频 ID）
     */
    public static String redisFastVideoV2PendingKey(Long trainingVideoId) {
        return "xsb_wlj:fast-video-v2:pending:" + trainingVideoId;
    }
}