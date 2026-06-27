package com.lingying.digitalhuman.core.mq.msg;

import lombok.Data;

@Data
public class AudioSynthesisTaskPayload {

    /**
     * 音频合成记录ID (作为taskId)
     */
    private Long synthesisId;

    /**
     * 用户ID
     */
    private Long userId;

    /**
     * 用来找到对应的sse连接发送消息给前端
     **/
    private String sseId;
}