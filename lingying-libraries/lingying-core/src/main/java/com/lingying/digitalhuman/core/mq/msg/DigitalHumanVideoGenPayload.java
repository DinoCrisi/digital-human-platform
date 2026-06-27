package com.lingying.digitalhuman.core.mq.msg;

import lombok.Data;

/**
 * 视频生数字人
 *
 * @since: 2026/5/6
 */
@Data
public class DigitalHumanVideoGenPayload {

    /**
     * sse连接ID
     **/
    private String sseId;

    /**
     * 任务ID
     **/
    private String taskId;

    /**
     * 数字人ID
     **/
    private Long digitalHumanId;

    /**
     * 用户ID
     **/
    private Long userId;


}