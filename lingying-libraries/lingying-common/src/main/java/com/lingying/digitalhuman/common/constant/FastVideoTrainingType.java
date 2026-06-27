package com.lingying.digitalhuman.common.constant;

/**
 * 快速创作 v2：训练视频来源类型
 */
public final class FastVideoTrainingType {

    private FastVideoTrainingType() {
    }

    /** 用户本页新上传训练视频（需先走训练任务，训练成功后再投视频生成） */
    public static final int NEW_UPLOAD = 1;

    /** 从已有训练视频库选择（已训练完成） */
    public static final int EXISTING = 2;

    /** 新上传流程占位音色 ID（前端假音色，表示训练完成后用训练视频绑定的音色；也可用 null 表示） */
    public static final long PLACEHOLDER_VOICE_ID = -1L;
}
