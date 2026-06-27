package com.lingying.digitalhuman.core.mq.msg;

import lombok.Data;

/**
 * 训练视频审核任务消息
 *
 * @since: 2026/5/6
 */
@Data
public class LicenseTaskPayload {

    /**
     * sse连接ID
     **/
    private String sseId;

    /**
     * 任务ID
     **/
    private String taskId;

    /**
     * 训练视频ID
     **/
    private Long videoId;

    /**
     * 是否需要发送 SSE 通知 (单条=true, 批量=false)
     **/
    private Boolean needNotify;

}