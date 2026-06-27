package com.lingying.digitalhuman.core.mq.msg;

import lombok.Data;

/**
 * 销售创作台一体化视频任务 MQ 载荷。
 */
@Data
public class SalesCreativeVideoTaskPayload {

    private Long projectId;

    private Long userId;

    private String sseId;
}
