package com.lingying.digitalhuman.core.json;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONException;
import com.alibaba.fastjson.JSONObject;

/**
 * FailReasonPayload 的 JSON 编解码 + 兼容旧格式（纯文本 reason/errorMsg）。
 */
public final class FailReasonCodec {

    private static final int MAX_REASON_LEN = 200;

    private FailReasonCodec() {
    }

    public static String toJson(String userReason, String systemFailReason) {
        String normalizedUserReason = StrUtil.blankToDefault(userReason, defaultUserReason());
        String normalizedSystemFailReason = StrUtil.blankToDefault(
                systemFailReason,
                StrUtil.blankToDefault(userReason, defaultUserReason())
        );
        FailReasonPayload payload = new FailReasonPayload(
                truncate(normalizedUserReason),
                truncate(normalizedSystemFailReason)
        );
        return JSON.toJSONString(payload);
    }

    public static FailReasonPayload fromAny(String jsonOrPlainText) {
        if (StrUtil.isBlank(jsonOrPlainText)) {
            return new FailReasonPayload(defaultUserReason(), "");
        }

        String raw = jsonOrPlainText.trim();
        if (!looksLikeJsonObject(raw)) {
            return new FailReasonPayload(raw, raw);
        }

        try {
            JSONObject obj = JSON.parseObject(raw);
            if (obj == null) {
                return new FailReasonPayload(raw, raw);
            }

            String userReason = obj.getString("userReason");
            String systemFailReason = obj.getString("systemFailReason");

            if (StrUtil.isAllBlank(userReason, systemFailReason)) {
                return new FailReasonPayload(raw, raw);
            }

            String normalizedUser = StrUtil.blankToDefault(userReason, defaultUserReason());
            String normalizedSys = StrUtil.blankToDefault(systemFailReason, normalizedUser);
            return new FailReasonPayload(normalizedUser, normalizedSys);
        } catch (JSONException ex) {
            return new FailReasonPayload(raw, raw);
        }
    }

    public static String resolveUserReason(String jsonOrPlainText) {
        if (StrUtil.isBlank(jsonOrPlainText)) {
            return defaultUserReason();
        }
        FailReasonPayload payload = fromAny(jsonOrPlainText.trim());
        if (shouldRetranslate(payload)) {
            FailReasonDomain domain = FailReasonTranslator.inferDomain(payload.getSystemFailReason());
            return FailReasonTranslator.translateSystemReason(payload.getSystemFailReason(), domain).getUserReason();
        }
        return payload.getUserReason();
    }

    public static String resolveSystemFailReason(String jsonOrPlainText) {
        return fromAny(jsonOrPlainText).getSystemFailReason();
    }

    private static boolean shouldRetranslate(FailReasonPayload payload) {
        if (payload == null || StrUtil.isBlank(payload.getUserReason())) {
            return true;
        }
        if (FailReasonTranslator.isTechnical(payload.getUserReason())) {
            return true;
        }
        return StrUtil.equals(payload.getUserReason(), payload.getSystemFailReason())
                && FailReasonTranslator.isTechnical(payload.getSystemFailReason());
    }

    private static boolean looksLikeJsonObject(String s) {
        return s.startsWith("{") && s.endsWith("}");
    }

    private static String truncate(String s) {
        if (StrUtil.isBlank(s)) {
            return s;
        }
        if (s.length() <= MAX_REASON_LEN) {
            return s;
        }
        return s.substring(0, MAX_REASON_LEN);
    }

    private static String defaultUserReason() {
        return "任务处理失败，请稍后重试";
    }
}
