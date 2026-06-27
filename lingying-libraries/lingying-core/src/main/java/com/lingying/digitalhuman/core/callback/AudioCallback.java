package com.lingying.digitalhuman.core.callback;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Data;

/**
 * 音频合成回调
 *
 * @since: 2026/5/7
 */
@Data
public class AudioCallback {

    /**
     * sse连接ID
     **/
    private String sseId;

    /**
     * 视频项目ID
     **/
    private String synthesisId;

    @JsonProperty("audio_id")
    private String audioId;

    /**
     * 音频合成状态 complete是合成成功
     **/
    @JsonProperty("status")
    private String status;

    /**
     * 音频url
     **/
    @JsonProperty("audio_url")
    private String audioUrl;

    /**
     * 音频时长（秒）
     **/
    @JsonProperty("duration")
    private String duration;

    /**
     * 音频时长（毫秒）
     **/
    @JsonProperty("duration_ms")
    private String durationMs;

    @JsonProperty("is_oss")
    private Boolean isOss;


}
