package com.lingying.digitalhuman.integration.digitalhuman.dto;

import lombok.Builder;
import lombok.Data;

/**
 * 成片视频元信息查询结果（厂商无关）。
 */
@Data
@Builder
public class VideoInfoResult {

    /** 可下载或播放的视频 URL */
    private String videoUrl;

    /** 时长描述（厂商原样字符串） */
    private String duration;

    /** 分辨率描述（厂商原样字符串） */
    private String resolution;
}
