package com.lingying.digitalhuman.web.support;

import cn.hutool.core.util.StrUtil;
import com.lingying.digitalhuman.core.json.FailReasonCodec;
import com.lingying.digitalhuman.core.json.FailReasonPayload;

/**
 * Web 侧 SSE 广播消费：统一解析失败原因并截断详情，供各 ResultConsumer 复用。
 */
public final class SseNotifyLogSupport {

    private static final int DEFAULT_DETAIL_MAX = 300;

    private SseNotifyLogSupport() {
    }

    public static ResolvedFailReason resolve(String reason, String reasonDetail) {
        FailReasonPayload payload = FailReasonCodec.fromAny(reason);
        String userReason = payload.getUserReason();
        String detail = StrUtil.blankToDefault(reasonDetail, payload.getSystemFailReason());
        return new ResolvedFailReason(userReason, detail);
    }

    public static String truncateDetail(String detail) {
        return StrUtil.subPre(detail, DEFAULT_DETAIL_MAX);
    }

    public record ResolvedFailReason(String userReason, String reasonDetail) {
    }
}
