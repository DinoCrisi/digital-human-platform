package com.lingying.digitalhuman.core.mq.msg;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 训练视频审核结果通知消息（schedule -> web）
 *
 * @since: 2026/5/6
 */
@Data
public class VideoAuditNotifyMsg {

    /**
     * sse连接ID
     **/
    @Schema(description = "sse连接ID")
    private String sseId;

    /**
     * 任务所属用户 ID；优先于 sseId 用于 SSE 广播。
     */
    @Schema(description = "任务所属用户ID")
    private Long userId;

    /**
     * 任务ID（web端生产者提供）
     **/
    @Schema(description = "任务ID")
    private String taskId;

    /**
     * 训练视频ID
     **/
    @Schema(description = "训练视频ID")
    private String videoId;

    /**
     * 状态: 1 授权成功 2 授权失败
     **/
    @Schema(description = "状态: 1 授权成功 2 授权失败")
    private Integer status;

    /**
     * 训练视频状态 0 未训练 1 已训练 2 训练失败
     **/
    @Schema(description = "训练视频状态 1 已训练 2 训练失败")
    private Integer trainingStatus;

    /**
     * 失败原因
     **/
    @Schema(description = "失败原因")
    private String reason;

    /**
     * 失败原因（详细）
     **/
    @Schema(description = "失败原因（详细）")
    private String reasonDetail;

    public boolean isSuccess() {
        return trainingStatus == 1;
    }

}
