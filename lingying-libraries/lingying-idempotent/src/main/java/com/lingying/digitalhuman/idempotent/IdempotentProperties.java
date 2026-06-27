package com.lingying.digitalhuman.idempotent;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 幂等性全局配置属性
 */
@ConfigurationProperties(prefix = "idempotent")
public class IdempotentProperties {

    /**
     * Redis key 前缀
     */
    private String prefix = "idempotent:lock:";

    /**
     * 默认锁定时间 (毫秒)
     */
    private long defaultExpireTime = 3000;

    /**
     * 默认错误提示
     */
    private String defaultMessage = "请求过于频繁，请稍后再试";

    // --- Getters and Setters ---
    public String getPrefix() {
        return prefix;
    }

    public void setPrefix(String prefix) {
        this.prefix = prefix;
    }

    public long getDefaultExpireTime() {
        return defaultExpireTime;
    }

    public void setDefaultExpireTime(long defaultExpireTime) {
        this.defaultExpireTime = defaultExpireTime;
    }

    public String getDefaultMessage() {
        return defaultMessage;
    }

    public void setDefaultMessage(String defaultMessage) {
        this.defaultMessage = defaultMessage;
    }
}