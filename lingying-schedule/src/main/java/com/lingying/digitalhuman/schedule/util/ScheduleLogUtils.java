package com.lingying.digitalhuman.schedule.util;

import cn.hutool.core.util.StrUtil;

import java.net.URI;

/**
 * schedule 侧日志安全工具：截断、防止泄露、避免日志爆量
 */
public final class ScheduleLogUtils {

    private ScheduleLogUtils() {
    }

    public static String truncate(String s, int maxLen) {
        if (s == null) {
            return null;
        }
        if (maxLen <= 0) {
            return "";
        }
        if (s.length() <= maxLen) {
            return s;
        }
        return s.substring(0, maxLen);
    }

    /**
     * 只保留 scheme://host[:port]/path，去掉 query/fragment，避免把签名、token 打到日志里。
     * 解析失败则返回截断后的原串。
     */
    public static String maskUrl(String url, int maxLen) {
        if (StrUtil.isBlank(url)) {
            return url;
        }
        String raw = url.trim();
        try {
            URI uri = URI.create(raw);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            int port = uri.getPort();
            String path = StrUtil.blankToDefault(uri.getPath(), "");
            if (scheme == null || host == null) {
                return truncate(raw, maxLen);
            }
            String authority = port > 0 ? host + ":" + port : host;
            return truncate(scheme + "://" + authority + path, maxLen);
        } catch (Exception e) {
            return truncate(raw, maxLen);
        }
    }

    public static String safeMessage(Throwable t, int maxLen) {
        if (t == null) {
            return null;
        }
        return truncate(t.getMessage(), maxLen);
    }
}

