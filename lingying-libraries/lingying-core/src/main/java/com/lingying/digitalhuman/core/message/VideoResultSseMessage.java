package com.lingying.digitalhuman.core.message;

import com.baomidou.mybatisplus.annotation.TableField;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 视频生成结果sse通知
 *
 * @since: 2026/5/13
 */
@Data
public class VideoResultSseMessage {

    /**
     * 状态: 0-生成中, 1-成功, 2-失败
     */
    private Integer status;

    /**
     * 视频项目ID
     **/
    private String videoProjectId;

    /**
     * 生成开始时间（视频结束排队开始生成）
     **/
    private String generatorStartTime;

    /**
     * 生成的视频url
     **/
    private String videoUrl;


    /**
     * 视频生成时长预估（单位秒）
     **/
    private Long generatorTotalTime;

    /**
     * 失败原因
     **/
    private String reason;

    /**
     * 失败原因明细
     **/
    private String reasonDetail;
}