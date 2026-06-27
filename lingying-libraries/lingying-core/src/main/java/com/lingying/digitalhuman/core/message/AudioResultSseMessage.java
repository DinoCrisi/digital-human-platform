package com.lingying.digitalhuman.core.message;

import lombok.Data;

@Data
public class AudioResultSseMessage {
    /**
     * 状态: 1 成功 2 失败
     */
    private Integer status;
    /**
     * 合成后的音频URL
     */
    private String resultAudioUrl;
    /**
     * 音频播放时长
     */
    private Integer duration;
    /**
     * 失败原因
     */
    private String reason;
}