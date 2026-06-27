package com.lingying.digitalhuman.core.mq.msg;

import com.alibaba.fastjson.annotation.JSONField;
import com.alibaba.fastjson.serializer.ToStringSerializer;
import lombok.Data;

/**
 * 数字人生成结果通知（schedule -> web -> SSE）
 */
@Data
public class DigitalHumanGenNotifyMsg {

    private String sseId;

    /**
     * 任务所属用户 ID；优先于 sseId 用于 SSE 广播。
     */
    private Long userId;

    private String taskId;

    @JSONField(serializeUsing = ToStringSerializer.class)
    private Long digitalHumanId;

    /**
     * 1-成功 2-失败
     */
    private Integer status;

    private String reason;

    /**
     * 成功时的训练视频地址（文字生数字人流程由图生视频产出）
     */
    private String trainingVideoUrl;
}
