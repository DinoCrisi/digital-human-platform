package com.lingying.digitalhuman.common.sse;

import cn.hutool.core.util.StrUtil;

/**
 * SSE 业务通知是否具备可推送目标（userId 或 sseId 至少其一）。
 */
public final class SseNotifyTargets {

    private SseNotifyTargets() {
    }

    public static boolean canPush(Long userId, String sseId) {
        return userId != null || StrUtil.isNotBlank(sseId);
    }
}
