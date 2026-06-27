package com.lingying.digitalhuman.integration.utils;

import cn.hutool.core.util.StrUtil;

import java.net.URI;
import java.util.Locale;

/**
 * 区分自有 OSS 永久资源与火山等第三方临时 URL。
 */
public final class MediaUrlClassifier {

    private MediaUrlClassifier() {
    }

    public static boolean isVolcTemporaryUrl(String url) {
        if (StrUtil.isBlank(url)) {
            return false;
        }
        String lower = url.trim().toLowerCase(Locale.ROOT);
        return lower.contains("volces.com")
                || lower.contains("doubao-seedance")
                || lower.contains("x-tos-algorithm");
    }

    public static boolean isOwnOssUrl(String url, String bucketName, String endpoint) {
        if (StrUtil.isBlank(url) || StrUtil.isBlank(bucketName) || StrUtil.isBlank(endpoint)) {
            return false;
        }
        try {
            URI uri = URI.create(url.trim());
            String host = uri.getHost();
            String path = uri.getPath();
            if (StrUtil.isBlank(host) || StrUtil.isBlank(path)) {
                return false;
            }
            String virtualHost = bucketName + "." + endpoint;
            return host.equalsIgnoreCase(virtualHost);
        } catch (Exception ex) {
            return false;
        }
    }
}
