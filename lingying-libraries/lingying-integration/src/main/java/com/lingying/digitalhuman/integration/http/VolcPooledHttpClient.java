package com.lingying.digitalhuman.integration.http;

import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Executors;

/**
 * 火山 OpenAPI / TOS 等外呼共用的连接池 HTTP 客户端。
 * <p>
 * 使用 {@link HttpClient} 复用 TCP/TLS 连接；对 CDN 节点 SSL reset 等瞬时网络错误退避重试直至成功，
 * 每次重试重新建连以便 DNS 可能解析到其他边缘节点。HTTP 业务错误（4xx/5xx）不重试。
 */
@Slf4j
public final class VolcPooledHttpClient {

    private static final long RETRY_BASE_MS = 500L;
    private static final long RETRY_MAX_SLEEP_MS = 30_000L;

    private static final HttpClient SHARED_CLIENT = newHttpClient(HttpClient.Redirect.NORMAL);

    /** 敏感 URL 抓取专用：禁止自动跟随重定向，避免白名单 host 被 302 绕过。 */
    private static final HttpClient NO_REDIRECT_CLIENT = newHttpClient(HttpClient.Redirect.NEVER);

    private static HttpClient newHttpClient(HttpClient.Redirect redirect) {
        return HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .followRedirects(redirect)
                .version(HttpClient.Version.HTTP_1_1)
                .executor(Executors.newFixedThreadPool(
                        Math.max(4, Runtime.getRuntime().availableProcessors()),
                        r -> {
                            Thread t = new Thread(r, "volc-http-pool");
                            t.setDaemon(true);
                            return t;
                        }))
                .build();
    }

    private VolcPooledHttpClient() {
    }

    public static String get(String url, Map<String, String> headers, int connectTimeoutMs, int readTimeoutMs)
            throws IOException {
        return get(url, headers, connectTimeoutMs, readTimeoutMs, -1);
    }

    public static String get(String url, Map<String, String> headers, int connectTimeoutMs, int readTimeoutMs,
                             int maxRetries) throws IOException {
        return retryUntilSuccess(url, "GET", () -> {
            HttpResponse<String> response = sendOnce("GET", url, null, headers, connectTimeoutMs, readTimeoutMs);
            return requireSuccessBody(response);
        }, maxRetries);
    }

    public static String post(String url, byte[] body, Map<String, String> headers,
                              int connectTimeoutMs, int readTimeoutMs) throws IOException {
        return post(url, body, headers, connectTimeoutMs, readTimeoutMs, -1);
    }

    public static String post(String url, byte[] body, Map<String, String> headers,
                              int connectTimeoutMs, int readTimeoutMs, int maxRetries) throws IOException {
        Objects.requireNonNull(body, "body");
        return retryUntilSuccess(url, "POST", () -> {
            HttpResponse<String> response = sendOnce("POST", url, body, headers, connectTimeoutMs, readTimeoutMs);
            return requireSuccessBody(response);
        }, maxRetries);
    }

    /**
     * 流式下载（不跟随重定向），用于 gpt-image 等需严格 host 校验的场景。
     */
    public static void downloadWithoutRedirect(String url, Map<String, String> headers,
                                               int connectTimeoutMs, int readTimeoutMs,
                                               StreamConsumer consumer) throws IOException {
        Objects.requireNonNull(consumer, "consumer");
        retryUntilSuccess(url, "GET(stream,no-redirect)", () -> {
            doDownloadOnce(NO_REDIRECT_CLIENT, url, headers, connectTimeoutMs, readTimeoutMs, consumer);
            return null;
        });
    }

    public static void download(String url, Map<String, String> headers,
                                int connectTimeoutMs, int readTimeoutMs,
                                StreamConsumer consumer) throws IOException {
        Objects.requireNonNull(consumer, "consumer");
        retryUntilSuccess(url, "GET(stream)", () -> {
            doDownloadOnce(SHARED_CLIENT, url, headers, connectTimeoutMs, readTimeoutMs, consumer);
            return null;
        });
    }

    public static boolean isTransientNetworkException(Throwable throwable) {
        if (throwable == null) {
            return false;
        }
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof InterruptedException) {
                return false;
            }
            if (current instanceof javax.net.ssl.SSLException) {
                return true;
            }
            String name = current.getClass().getSimpleName();
            if ("SocketException".equals(name) || "SocketTimeoutException".equals(name)) {
                return true;
            }
            String msg = current.getMessage();
            if (msg != null) {
                String lower = msg.toLowerCase();
                if (lower.contains("connection reset")
                        || lower.contains("connection refused")
                        || lower.contains("broken pipe")
                        || lower.contains("unexpected end of stream")
                        || lower.contains("handshake")
                        || lower.contains("timed out")
                        || lower.contains("timeout")
                        || lower.contains("ssl_error_syscall")
                        || lower.contains("errno=104")) {
                    return true;
                }
            }
            current = current.getCause();
        }
        return false;
    }

    public static boolean isTransientNetworkErrorMessage(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        return isTransientNetworkException(new IOException(message));
    }

    @FunctionalInterface
    public interface StreamConsumer {
        void consume(InputStream inputStream, long contentLength) throws IOException;
    }

    @FunctionalInterface
    private interface IoCallable<T> {
        T call() throws IOException;
    }

    private static <T> T retryUntilSuccess(String url, String method, IoCallable<T> callable) throws IOException {
        return retryUntilSuccess(url, method, callable, -1);
    }

    private static <T> T retryUntilSuccess(String url, String method, IoCallable<T> callable, int maxRetries)
            throws IOException {
        int attempt = 0;
        while (true) {
            attempt++;
            try {
                return callable.call();
            } catch (IOException e) {
                if (!isTransientNetworkException(e)) {
                    throw e;
                }
                if (maxRetries >= 0 && attempt > maxRetries) {
                    throw new IOException("exceeded max retries (" + maxRetries + "): " + e.getMessage(), e);
                }
                sleepBeforeRetry(url, method, attempt, e);
            }
        }
    }

    private static String requireSuccessBody(HttpResponse<String> response) throws IOException {
        int code = response.statusCode();
        String respBody = response.body() == null ? "" : response.body();
        if (code < 200 || code >= 300) {
            throw new IOException("HTTP " + code + " body=" + abbreviate(respBody, 1200));
        }
        return respBody;
    }

    private static void doDownloadOnce(HttpClient client, String url, Map<String, String> headers,
                                       int connectTimeoutMs, int readTimeoutMs,
                                       StreamConsumer consumer) throws IOException {
        HttpRequest request = buildRequest("GET", url, null, headers, connectTimeoutMs, readTimeoutMs);
        HttpResponse<InputStream> response;
        try {
            response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("下载被中断", e);
        }
        int code = response.statusCode();
        if (code >= 300 && code < 400) {
            throw new IOException("HTTP redirect " + code + " (redirects disabled)");
        }
        if (code < 200 || code >= 300) {
            try (InputStream err = response.body()) {
                if (err != null) {
                    err.readAllBytes();
                }
            }
            throw new IOException("HTTP " + code);
        }
        long contentLength = response.headers().firstValueAsLong("Content-Length").orElse(-1L);
        try (InputStream body = response.body()) {
            consumer.consume(body, contentLength);
        }
    }

    private static HttpResponse<String> sendOnce(String method, String url, byte[] body,
                                                 Map<String, String> headers,
                                                 int connectTimeoutMs, int readTimeoutMs) throws IOException {
        HttpRequest request = buildRequest(method, url, body, headers, connectTimeoutMs, readTimeoutMs);
        try {
            return SHARED_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("HTTP 请求被中断", e);
        }
    }

    private static HttpRequest buildRequest(String method, String url, byte[] body,
                                            Map<String, String> headers,
                                            int connectTimeoutMs, int readTimeoutMs) {
        int connectMs = Math.max(1000, connectTimeoutMs);
        int readMs = Math.max(1000, readTimeoutMs);
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofMillis((long) connectMs + readMs))
                .header("User-Agent", "lingying-integration/1.0");
        if (headers != null) {
            for (Map.Entry<String, String> entry : headers.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null && !isRestrictedHeader(entry.getKey())) {
                    builder.header(entry.getKey(), entry.getValue());
                }
            }
        }
        if ("POST".equalsIgnoreCase(method)) {
            builder.POST(HttpRequest.BodyPublishers.ofByteArray(body == null ? new byte[0] : body));
        } else {
            builder.GET();
        }
        return builder.build();
    }

    private static boolean isRestrictedHeader(String name) {
        if (name == null) {
            return true;
        }
        return switch (name.toLowerCase()) {
            case "host", "connection", "content-length", "expect", "upgrade", "http2-settings" -> true;
            default -> false;
        };
    }

    private static void sleepBeforeRetry(String url, String method, int attempt, Exception e) {
        long sleepMs = Math.min(RETRY_BASE_MS * attempt, RETRY_MAX_SLEEP_MS);
        log.warn("Volc HTTP {} 瞬时网络错误 url={}, attempt={}, {}ms 后重试: {}",
                method, abbreviateUrl(url), attempt, sleepMs, e.getMessage());
        try {
            Thread.sleep(sleepMs);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new UncheckedIOException(new IOException("重试等待被中断", ie));
        }
    }

    public static Map<String, String> headers(String... kv) {
        Map<String, String> map = new LinkedHashMap<>();
        if (kv == null) {
            return map;
        }
        for (int i = 0; i + 1 < kv.length; i += 2) {
            map.put(kv[i], kv[i + 1]);
        }
        return map;
    }

    private static String abbreviateUrl(String url) {
        if (url == null) {
            return "";
        }
        int q = url.indexOf('?');
        return q > 0 ? url.substring(0, q) + "?..." : url;
    }

    private static String abbreviate(String s, int max) {
        if (s == null) {
            return "";
        }
        String t = s.replace('\r', ' ').replace('\n', ' ').trim();
        return t.length() <= max ? t : t.substring(0, max) + "...";
    }
}
