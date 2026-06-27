package com.lingying.digitalhuman.integration.volcengine.portable;

import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.integration.http.VolcPooledHttpClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * portable 包内共用的方舟 HTTP 调用（Bearer）。
 */
final class PortableArkHttpSupport {

    private static final Logger log = LoggerFactory.getLogger(PortableArkHttpSupport.class);

    private PortableArkHttpSupport() {
    }

    static String postJsonBearer(String urlStr, String body, String bearerToken,
                                 int connectTimeoutMs, int readTimeoutMs) {
        String effectiveBody = body == null ? "{}" : body;
        int connectMs = Math.max(1000, connectTimeoutMs);
        int readMs = Math.max(1000, readTimeoutMs);
        long startMs = System.currentTimeMillis();
        log.info("PortableArkHttp POST 开始 url={}, bodyBytes={}, connectTimeoutMs={}, readTimeoutMs={}",
                urlStr, effectiveBody.getBytes(StandardCharsets.UTF_8).length, connectMs, readMs);
        try {
            Map<String, String> headers = VolcPooledHttpClient.headers(
                    "Content-Type", "application/json",
                    "Authorization", "Bearer " + bearerToken);
            String resp = VolcPooledHttpClient.post(urlStr, effectiveBody.getBytes(StandardCharsets.UTF_8),
                    headers, connectMs, readMs);
            long elapsedMs = System.currentTimeMillis() - startMs;
            log.info("PortableArkHttp POST 完成 url={}, elapsedMs={}, respBytes={}",
                    urlStr, elapsedMs, resp.length());
            return resp;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            long elapsedMs = System.currentTimeMillis() - startMs;
            log.error("PortableArkHttp POST 异常 url={}, elapsedMs={}, connectTimeoutMs={}, readTimeoutMs={}, err={}",
                    urlStr, elapsedMs, connectMs, readMs, e.getMessage());
            throw BusinessException.error("方舟 HTTP 请求异常: " + e.getMessage());
        }
    }

    static String getJsonBearer(String urlStr, String bearerToken, int connectTimeoutMs, int readTimeoutMs) {
        int connectMs = Math.max(1000, connectTimeoutMs);
        int readMs = Math.max(1000, readTimeoutMs);
        long startMs = System.currentTimeMillis();
        log.debug("PortableArkHttp GET 开始 url={}, connectTimeoutMs={}, readTimeoutMs={}", urlStr, connectMs, readMs);
        try {
            Map<String, String> headers = VolcPooledHttpClient.headers(
                    "Authorization", "Bearer " + bearerToken,
                    "Content-Type", "application/json");
            String resp = VolcPooledHttpClient.get(urlStr, headers, connectMs, readMs);
            long elapsedMs = System.currentTimeMillis() - startMs;
            log.debug("PortableArkHttp GET 完成 url={}, elapsedMs={}, status={}",
                    urlStr, elapsedMs, abbreviateTaskStatus(resp));
            return resp;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            long elapsedMs = System.currentTimeMillis() - startMs;
            log.warn("PortableArkHttp GET 异常 url={}, elapsedMs={}, err={}", urlStr, elapsedMs, e.getMessage());
            throw BusinessException.error("方舟 HTTP 查询异常: " + e.getMessage());
        }
    }

    static boolean isTransientNetworkError(BusinessException e) {
        return VolcPooledHttpClient.isTransientNetworkErrorMessage(e == null ? null : e.getMessage());
    }

    private static String abbreviateTaskStatus(String json) {
        if (json == null || json.isEmpty()) {
            return "";
        }
        int idx = json.indexOf("\"status\"");
        if (idx < 0) {
            return abbreviate(json, 120);
        }
        return abbreviate(json.substring(idx), 160);
    }

    private static String abbreviate(String s, int max) {
        if (s == null) {
            return "";
        }
        String t = s.replace('\r', ' ').replace('\n', ' ').trim();
        return t.length() <= max ? t : t.substring(0, max) + "...";
    }
}
