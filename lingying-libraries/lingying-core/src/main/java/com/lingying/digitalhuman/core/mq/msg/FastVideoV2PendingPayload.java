package com.lingying.digitalhuman.core.mq.msg;

import lombok.Data;

/**
 * 快速创作 v2：新上传训练视频时，训练完成前先把作品挂起，训练成功后补全第三方 ID 并投递常规视频生成。
 */
@Data
public class FastVideoV2PendingPayload {

    /**
     * 新建训练视频 ID，用于 Redis 关联键（与 {@link com.lingying.digitalhuman.common.constants.MqTopicConstants#redisFastVideoV2PendingKey} 一致）。
     */
    private Long trainingVideoId;

    private Long projectId;

    private Long userId;

    private String sseId;

    /**
     * {@code >0}：用户另选的已训练音色；{@code null}/{@code <=0}：训练完成后使用训练视频绑定的音色。
     */
    private Long overrideVoiceId;
}
