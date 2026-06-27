package com.lingying.digitalhuman.tmpfeaturelimit;

import cn.hutool.core.util.StrUtil;
import com.lingying.digitalhuman.common.exception.BusinessException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.Base64;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * 「销售创作台」限额豁免 token：服务端签发 + 服务端校验（前端不可伪造）。
 *
 * <p>token 格式：base64url(payloadJson) + "." + hex(hmac_sha256(secret, payloadJson))</p>
 */
public class TmpFeatureLimitBypassTokenService {

    public static final String HEADER_TOKEN = "X-Lingying-Bypass-Token";
    public static final String DEFAULT_PURPOSE = "sales-creative";

    private static final Base64.Encoder B64_URL_NO_PAD = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder B64_URL = Base64.getUrlDecoder();

    private final TmpFeatureLimitProperties properties;
    private final Clock clock;

    public TmpFeatureLimitBypassTokenService(TmpFeatureLimitProperties properties, Clock clock) {
        this.properties = Objects.requireNonNull(properties, "properties");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public boolean isEnabled() {
        TmpFeatureLimitProperties.Bypass bypass = properties.getBypass();
        return bypass != null && bypass.isEnabled() && StrUtil.isNotBlank(bypass.getTokenSecret());
    }

    /**
     * 签发短期 token（只用于触发 bypass，不做授权/登录替代）。
     */
    public String issueToken(long userId, String purpose, int requestedTtlSeconds) {
        ensureIssuable();
        if (userId <= 0) {
            throw BusinessException.error("userId 无效，无法签发 bypass token");
        }
        TmpFeatureLimitProperties.Bypass bypass = properties.getBypass();
        String p = StrUtil.blankToDefault(purpose, bypass.getAllowedPurpose());
        if (!p.equals(bypass.getAllowedPurpose())) {
            throw BusinessException.error("purpose 不允许: " + p);
        }

        int maxTtl = Math.max(1, bypass.getTokenMaxTtlSeconds());
        int ttl = Math.min(Math.max(1, requestedTtlSeconds), maxTtl);
        long iat = clock.millis();
        long exp = iat + ttl * 1000L;

        String payload = buildPayloadJson(userId, p, iat, exp,
                bypass.getAllowedFeatureCodes(), bypass.getAllowedPaths());
        String payloadB64 = B64_URL_NO_PAD.encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        String sigHex = hmacSha256Hex(bypass.getTokenSecret(), payload);
        return payloadB64 + "." + sigHex;
    }

    /**
     * 校验 token，并判断当前请求是否允许 bypass。
     *
     * @return true 表示：跳过 hasRemaining 与 consumeOnce。
     */
    public boolean shouldBypass(String token,
                                long currentUserId,
                                String requestPath,
                                String featureCode) {
        if (!isEnabled()) {
            return false;
        }
        if (StrUtil.isBlank(token) || currentUserId <= 0) {
            return false;
        }
        TmpFeatureLimitProperties.Bypass bypass = properties.getBypass();
        if (!bypass.getAllowedFeatureCodes().contains(featureCode)) {
            return false;
        }
        if (!bypass.getAllowedPaths().contains(requestPath)) {
            return false;
        }
        VerifiedPayload payload = verifyToken(token);
        if (payload == null) {
            return false;
        }
        if (payload.userId != currentUserId) {
            return false;
        }
        if (!bypass.getAllowedPurpose().equals(payload.purpose)) {
            return false;
        }
        // payload 里也带 allowlist，进一步收窄（token 只能做它声明的范围）
        if (!payload.allowedFeatureCodes.contains(featureCode)) {
            return false;
        }
        if (!payload.allowedPaths.contains(requestPath)) {
            return false;
        }
        return true;
    }

    /**
     * 仅校验 token 的签名与有效期，返回 payload（用于签发接口回显 exp 等）。
     */
    public VerifiedPayload verifyToken(String token) {
        if (!isEnabled()) {
            return null;
        }
        String trimmed = token.trim();
        int dot = trimmed.lastIndexOf('.');
        if (dot <= 0 || dot == trimmed.length() - 1) {
            return null;
        }
        String payloadB64 = trimmed.substring(0, dot);
        String sigHex = trimmed.substring(dot + 1);
        String payloadJson;
        try {
            payloadJson = new String(B64_URL.decode(payloadB64), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
        TmpFeatureLimitProperties.Bypass bypass = properties.getBypass();
        String expected = hmacSha256Hex(bypass.getTokenSecret(), payloadJson);
        if (!constantTimeEqualsHex(expected, sigHex)) {
            return null;
        }
        VerifiedPayload payload = VerifiedPayload.parse(payloadJson);
        if (payload == null) {
            return null;
        }
        long now = clock.millis();
        if (payload.expMs <= now || payload.iatMs > now + 1_000L) {
            return null;
        }
        return payload;
    }

    private void ensureIssuable() {
        if (!isEnabled()) {
            throw BusinessException.error("bypass token 未启用或未配置 secret");
        }
    }

    private static String buildPayloadJson(long userId,
                                           String purpose,
                                           long iatMs,
                                           long expMs,
                                           Set<String> allowedFeatureCodes,
                                           Set<String> allowedPaths) {
        // 手写 JSON：避免引入额外依赖；字段固定、内容简单
        String nonce = UUID.randomUUID().toString().replace("-", "");
        return "{"
                + "\"sub\":" + userId + ","
                + "\"purpose\":\"" + escapeJson(purpose) + "\","
                + "\"iat\":" + iatMs + ","
                + "\"exp\":" + expMs + ","
                + "\"nonce\":\"" + nonce + "\","
                + "\"allowedFeatureCodes\":" + toJsonArray(allowedFeatureCodes) + ","
                + "\"allowedPaths\":" + toJsonArray(allowedPaths)
                + "}";
    }

    private static String toJsonArray(Set<String> values) {
        if (values == null || values.isEmpty()) {
            return "[]";
        }
        StringBuilder sb = new StringBuilder("[");
        boolean first = true;
        for (String v : values) {
            if (v == null) continue;
            if (!first) sb.append(',');
            first = false;
            sb.append('"').append(escapeJson(v)).append('"');
        }
        sb.append(']');
        return sb.toString();
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String hmacSha256Hex(String secret, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] bytes = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return toHex(bytes);
        } catch (Exception e) {
            throw new IllegalStateException("HmacSHA256 计算失败", e);
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(Character.forDigit((b >> 4) & 0xF, 16));
            sb.append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString();
    }

    private static boolean constantTimeEqualsHex(String expectedHex, String actualHex) {
        if (expectedHex == null || actualHex == null) {
            return false;
        }
        byte[] a = expectedHex.toLowerCase().getBytes(StandardCharsets.UTF_8);
        byte[] b = actualHex.toLowerCase().getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(a, b);
    }

    public static final class VerifiedPayload {
        public final long userId;
        public final String purpose;
        public final long iatMs;
        public final long expMs;
        public final Set<String> allowedFeatureCodes;
        public final Set<String> allowedPaths;

        private VerifiedPayload(long userId,
                                String purpose,
                                long iatMs,
                                long expMs,
                                Set<String> allowedFeatureCodes,
                                Set<String> allowedPaths) {
            this.userId = userId;
            this.purpose = purpose;
            this.iatMs = iatMs;
            this.expMs = expMs;
            this.allowedFeatureCodes = allowedFeatureCodes;
            this.allowedPaths = allowedPaths;
        }

        static VerifiedPayload parse(String json) {
            if (json == null || json.isBlank()) {
                return null;
            }
            try {
                // 极简解析：只解析本 token 需要的字段。格式由本类签发保证。
                long sub = readLong(json, "\"sub\":");
                String purpose = readString(json, "\"purpose\":\"");
                long iat = readLong(json, "\"iat\":");
                long exp = readLong(json, "\"exp\":");
                Set<String> f = readStringSet(json, "\"allowedFeatureCodes\":");
                Set<String> p = readStringSet(json, "\"allowedPaths\":");
                if (sub <= 0 || purpose == null || purpose.isBlank() || exp <= 0) {
                    return null;
                }
                return new VerifiedPayload(sub, purpose, iat, exp, f, p);
            } catch (Exception e) {
                return null;
            }
        }

        private static long readLong(String json, String key) {
            int idx = json.indexOf(key);
            if (idx < 0) return 0;
            int start = idx + key.length();
            int end = start;
            while (end < json.length() && (Character.isDigit(json.charAt(end)) || json.charAt(end) == '-')) {
                end++;
            }
            String raw = json.substring(start, end);
            return Long.parseLong(raw);
        }

        private static String readString(String json, String prefix) {
            int idx = json.indexOf(prefix);
            if (idx < 0) return null;
            int start = idx + prefix.length();
            int end = json.indexOf('"', start);
            if (end < 0) return null;
            return json.substring(start, end);
        }

        private static Set<String> readStringSet(String json, String prefix) {
            int idx = json.indexOf(prefix);
            if (idx < 0) return Set.of();
            int start = json.indexOf('[', idx);
            int end = json.indexOf(']', start);
            if (start < 0 || end < 0 || end <= start) return Set.of();
            String body = json.substring(start + 1, end).trim();
            if (body.isEmpty()) return Set.of();
            java.util.Set<String> out = new java.util.LinkedHashSet<>();
            // split by "," between quotes; payload is generated by our own signer so safe to do simple split
            String[] parts = body.split(",");
            for (String part : parts) {
                String t = part.trim();
                if (t.startsWith("\"") && t.endsWith("\"") && t.length() >= 2) {
                    out.add(t.substring(1, t.length() - 1));
                }
            }
            return out;
        }
    }
}

