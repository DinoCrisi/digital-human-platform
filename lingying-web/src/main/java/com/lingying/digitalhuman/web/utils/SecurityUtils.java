package com.lingying.digitalhuman.web.utils;

import cn.dev33.satoken.stp.StpUtil;
import com.lingying.digitalhuman.common.sse.SseSessionIds;
import com.lingying.digitalhuman.common.utils.BaseContextHandler;

public class SecurityUtils {

    public static Long getUserId() {
        return StpUtil.getLoginIdAsLong();
    }

    public static String getClientId() {
        return BaseContextHandler.get("clientId");
    }

    public static void setClientId(String clientId) {
        BaseContextHandler.set("clientId", clientId);
    }

    /**
     * 与 {@link #getSseId()} 规则一致：{@code userId|clientId}，供建连与业务推送共用。
     */
    public static String buildSseSessionId(Long userId, String clientId) {
        return SseSessionIds.build(userId, clientId);
    }

    public static String getSseId() {
        return buildSseSessionId(getUserId(), getClientId());
    }
}
