package com.lingying.digitalhuman.core.mq.msg;

import lombok.Data;

/**
 * 文生图结果通知（schedule -> Redis -> web SSE）
 */
@Data
public class TextGenImageNotifyMsg {

    private String sseId;

    /**
     * 任务所属用户 ID；优先于 sseId 用于 SSE 广播。
     */
    private Long userId;

    /**
     * 图片任务 ID（t_asset_img.id）
     */
    private String taskId;

    /**
     * 状态：1-生成成功，2-生成失败
     */
    private Integer status;

    /**
     * 成功时的图片 URL
     */
    private String imgUrl;

    /**
     * 失败原因
     */
    private String reason;
}
