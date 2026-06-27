package com.lingying.digitalhuman.common.sse;

import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.StrUtil;

/**
 * SSE 会话标识：建连与业务侧约定 {@code userId|clientId}。
 */
public final class SseSessionIds {

    public static final String DELIMITER = "|";

    private SseSessionIds() {
    }

    public static String build(Long userId, String clientId) {
        return "%s%s%s".formatted(userId, DELIMITER, StrUtil.blankToDefault(clientId, ""));
    }

    /**
     * 从 sseId 解析 userId；格式不符或无法解析时返回 null。
     */
    public static Long parseUserId(String sseId) {
        if (StrUtil.isBlank(sseId)) {
            return null;
        }
        int idx = sseId.indexOf(DELIMITER);
        if (idx <= 0) {
            return null;
        }
        String userPart = sseId.substring(0, idx).trim();
        if (!NumberUtil.isLong(userPart)) {
            return null;
        }
        return Long.parseLong(userPart);
    }
}
