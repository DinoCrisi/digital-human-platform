package com.lingying.digitalhuman.schedule.salescreative.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 销售创作台 · 空镜 FFmpeg 合成配置（通过 JAVE2 内置 FFmpeg，无需配置本机 executable/ffprobe）。
 */
@Data
@Component
@ConfigurationProperties(prefix = "sales.broll.ffmpeg")
public class SalesBrollFfmpegProperties {

    private Boolean enabled = true;

    /** 临时工作目录，空则使用系统 tmp/sales-broll-compose */
    private String workDir = "";

    private int commandTimeoutSec = 900;

    private int defaultWidth = 1080;

    private int defaultHeight = 1920;

    private String ossKeyPrefix = "lingying/sales/broll-compose";

    /** 合成前拉取远程 mp4：连接超时（秒） */
    private int downloadConnectTimeoutSec = 60;

    /** 合成前拉取远程 mp4：读超时（秒） */
    private int downloadReadTimeoutSec = 600;

    /** HTTP 下载失败重试次数 */
    private int downloadMaxRetries = 3;
}
