package com.lingying.digitalhuman.schedule.salescreative.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 销售创作台 · 空镜合成前豆包听写配置。
 */
@Data
@Component
@ConfigurationProperties(prefix = "sales.broll.asr")
public class SalesBrollAsrProperties {

    /** 是否在合成前调用豆包对口播视频听写并对齐时间轴 */
    private Boolean enabled = true;

    /** 听写超时（秒） */
    private int timeoutSec = 300;

    /** 上传到 OSS 的临时 key 前缀 */
    private String ossKeyPrefix = "lingying/sales/broll-asr";
}
