package com.lingying.digitalhuman.integration.volcengine.support;

import cn.hutool.core.util.StrUtil;

import java.util.Base64;

/**
 * gpt-image 提交体 {@code image} 字段编码（t8star 异步接口要求 data URI 或可被解析的 base64）。
 */
public final class GptImageSourceInputEncoder {

    private GptImageSourceInputEncoder() {
    }

    public static String toDataUri(byte[] imageBytes, String sourceHint) {
        if (imageBytes == null || imageBytes.length == 0) {
            throw new IllegalArgumentException("imageBytes is empty");
        }
        String mime = detectMimeType(imageBytes, sourceHint);
        return "data:" + mime + ";base64," + Base64.getEncoder().encodeToString(imageBytes);
    }

    static String detectMimeType(byte[] bytes, String sourceHint) {
        if (bytes.length >= 3 && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8) {
            return "image/jpeg";
        }
        if (bytes.length >= 4 && bytes[0] == 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47) {
            return "image/png";
        }
        if (bytes.length >= 12
                && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return "image/webp";
        }
        String lower = StrUtil.nullToEmpty(sourceHint).toLowerCase();
        if (lower.contains(".png")) {
            return "image/png";
        }
        if (lower.contains(".webp")) {
            return "image/webp";
        }
        return "image/jpeg";
    }
}
