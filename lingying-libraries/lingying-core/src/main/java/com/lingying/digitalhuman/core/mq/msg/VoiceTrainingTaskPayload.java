package com.lingying.digitalhuman.core.mq.msg;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 音色训练
 *
 * @since: 2026/5/6
 */
@Data
public class VoiceTrainingTaskPayload {

    /**
     * sse连接ID
     **/
    @Schema(description = "sse连接ID")
    private String sseId;

    /**
     * 任务ID（web端生产者提供）
     **/
    @Schema(description = "任务ID")
    private String taskId;

    /**
     * 音色ID
     **/
    @Schema(description = "音色ID")
    private Long voiceId;


}
