package com.lingying.digitalhuman.core.callback;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

/**
 * 音频合成回调
 *
 * @since: 2026/5/7
 */
@Data
public class VideoCallback {

    /**
     * sse连接ID
     **/
    private String sseId;

    /**
     * 视频项目ID
     **/
    private String videoId;

    @JsonProperty("task_code")
    private String taskCode;

    @JsonProperty("video_id")
    private String thirdpartyVideoId;

    private String status;

    @JsonProperty("video_url")
    private String videoUrl;

    private Integer progress;

    private String message;

    /**
     * 视频分辨率
     **/
    @JsonProperty("resolution")
    private String resolution;

    /**
     * 视频时长
     **/
    @JsonProperty("duration")
    private String duration;

}
