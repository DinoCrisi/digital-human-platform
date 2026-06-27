package com.lingying.digitalhuman.schedule.salescreative.service.broll;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.schedule.salescreative.config.SalesBrollSeedance2Properties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.net.SocketTimeoutException;
import java.util.concurrent.Semaphore;

/**
 * 销售创作台专用 Seedance2 空镜视频 HTTP 客户端（t8star 异步视频 API）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SalesBrollSeedance2HttpClient {

    private static final String STATUS_SUCCESS = "SUCCESS";

    private final SalesBrollSeedance2Properties properties;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private volatile Semaphore apiConcurrencyLimiter;

    /**
     * 根据提示词提交空镜视频任务并轮询至完成，返回 mp4 URL。
     */
    public String generateBrollVideo(String prompt, double requestedDurationSec) {
        if (!properties.isConfigured()) {
            throw BusinessException.error("销售空镜 Seedance2.0 未配置");
        }
        if (StrUtil.isBlank(prompt)) {
            throw BusinessException.error("空镜提示词不能为空");
        }

        int durationSec = properties.clampGenerationDurationSeconds(requestedDurationSec);
        String submitUrl = trimTrailingSlash(properties.getBaseUrl());
        Semaphore limiter = apiLimiter();
        boolean acquired = false;
        try {
            limiter.acquire();
            acquired = true;
            ObjectNode body = objectMapper.createObjectNode();
            body.put("model", properties.getModel().trim());
            body.put("prompt", prompt.trim());
            body.put("ratio", StrUtil.blankToDefault(properties.getVideoRatio(), "9:16"));
            body.put("duration", durationSec);

            RestTemplate restTemplate = buildRestTemplate();
            HttpHeaders headers = jsonAuthHeaders();
            HttpEntity<String> entity = new HttpEntity<>(objectMapper.writeValueAsString(body), headers);

            log.info("[销售创作台·空镜] Seedance2 提交视频 POST {} model={} durationSec={}",
                    submitUrl, properties.getModel(), durationSec);
            ResponseEntity<String> response = exchangeWithIoRetry(
                    () -> restTemplate.exchange(submitUrl, HttpMethod.POST, entity, String.class),
                    "提交空镜视频", null, 0);
            if (response.getStatusCode() != HttpStatus.OK || StrUtil.isBlank(response.getBody())) {
                throw BusinessException.error("空镜生视频 HTTP 异常: " + response.getStatusCode());
            }

            String taskId = parseTaskId(response.getBody());
            log.info("[销售创作台·空镜] 视频任务已提交 taskId={}", taskId);
            return pollVideoUntilDone(submitUrl, taskId, restTemplate, headers);
        } catch (BusinessException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw BusinessException.error("空镜生视频被中断");
        } catch (Exception e) {
            log.error("[销售创作台·空镜] Seedance2 视频请求失败", e);
            throw BusinessException.error("空镜生视频失败: " + e.getMessage());
        } finally {
            if (acquired) {
                limiter.release();
            }
        }
    }

    private String pollVideoUntilDone(String submitUrl, String taskId, RestTemplate restTemplate, HttpHeaders headers)
            throws Exception {
        String pollUrl = submitUrl + "/" + taskId;
        long deadline = System.currentTimeMillis() + properties.getPollMaxWaitMs();
        long interval = Math.max(2000L, properties.getPollIntervalMs());
        int round = 0;

        while (System.currentTimeMillis() < deadline) {
            round++;
            ResponseEntity<String> pollResp = exchangeWithIoRetry(
                    () -> restTemplate.exchange(pollUrl, HttpMethod.GET, new HttpEntity<>(headers), String.class),
                    "轮询空镜视频", taskId, round);
            if (pollResp.getStatusCode() != HttpStatus.OK || StrUtil.isBlank(pollResp.getBody())) {
                throw BusinessException.error("空镜视频轮询 HTTP 异常: " + pollResp.getStatusCode());
            }

            JsonNode root = objectMapper.readTree(pollResp.getBody());
            String status = root.path("status").asText("");
            String progress = root.path("progress").asText("");
            log.info("[销售创作台·空镜] t8star 轮询 taskId={} round={} status={} progress={}",
                    taskId, round, status, progress);

            if (STATUS_SUCCESS.equalsIgnoreCase(status)) {
                String output = root.path("data").path("output").asText(null);
                if (StrUtil.isNotBlank(output)) {
                    return output.trim();
                }
                throw BusinessException.error("空镜生视频成功但未返回 output");
            }

            if ("FAILURE".equalsIgnoreCase(status) || "FAILED".equalsIgnoreCase(status)) {
                String reason = root.path("fail_reason").asText("视频生成失败");
                throw BusinessException.error("空镜生视频失败: " + reason);
            }

            Thread.sleep(interval);
        }

        throw BusinessException.error("空镜视频生成超时（超过 " + (properties.getPollMaxWaitMs() / 1000) + " 秒）");
    }

    private String parseTaskId(String raw) throws Exception {
        JsonNode root = objectMapper.readTree(raw);
        JsonNode error = root.path("error");
        if (!error.isMissingNode() && !error.isNull()) {
            throw BusinessException.error("空镜生视频失败: " + error.path("message").asText(error.toString()));
        }
        String taskId = root.path("task_id").asText(null);
        if (StrUtil.isBlank(taskId)) {
            taskId = root.path("id").asText(null);
        }
        if (StrUtil.isBlank(taskId)) {
            throw BusinessException.error("空镜生视频未返回 task_id");
        }
        return taskId.trim();
    }

    private HttpHeaders jsonAuthHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(properties.getApiKey().trim());
        return headers;
    }

    private RestTemplate buildRestTemplate() {
        org.springframework.http.client.SimpleClientHttpRequestFactory factory =
                new org.springframework.http.client.SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(properties.getConnectTimeoutMs());
        factory.setReadTimeout(properties.getReadTimeoutMs());
        return new RestTemplate(factory);
    }

    private Semaphore apiLimiter() {
        Semaphore existing = apiConcurrencyLimiter;
        if (existing != null) {
            return existing;
        }
        synchronized (this) {
            if (apiConcurrencyLimiter == null) {
                int permits = Math.max(1, properties.getMaxConcurrentApiCalls());
                apiConcurrencyLimiter = new Semaphore(permits, true);
                log.info("[销售创作台·空镜] t8star 并发上限 permits={}", permits);
            }
            return apiConcurrencyLimiter;
        }
    }

    @FunctionalInterface
    private interface RestExchangeCall {
        ResponseEntity<String> call() throws Exception;
    }

    private ResponseEntity<String> exchangeWithIoRetry(
            RestExchangeCall call,
            String action,
            String taskId,
            int pollRound) throws Exception {
        int maxRetries = Math.max(1, properties.getPollIoMaxRetries());
        Exception last = null;
        for (int attempt = 1; attempt <= maxRetries; attempt++) {
            try {
                return call.call();
            } catch (Exception e) {
                last = e;
                if (!isTransientIoError(e) || attempt >= maxRetries) {
                    throw e;
                }
                log.warn("[销售创作台·空镜] {} IO 瞬态失败将重试 taskId={} pollRound={} attempt={}/{}: {}",
                        action, taskId, pollRound, attempt, maxRetries, e.getMessage());
                Thread.sleep(Math.max(500L, properties.getPollIoRetryDelayMs()));
            }
        }
        throw last != null ? last : new IllegalStateException(action + " 失败");
    }

    private static boolean isTransientIoError(Throwable e) {
        Throwable cur = e;
        while (cur != null) {
            if (cur instanceof SocketTimeoutException) {
                return true;
            }
            if (cur instanceof ResourceAccessException) {
                return true;
            }
            String msg = cur.getMessage();
            if (msg != null && (msg.contains("Read timed out")
                    || msg.contains("Connection timed out")
                    || msg.contains("Connection reset")
                    || msg.contains("Broken pipe"))) {
                return true;
            }
            cur = cur.getCause();
        }
        return false;
    }

    private static String trimTrailingSlash(String url) {
        if (url == null) {
            return "";
        }
        String t = url.trim();
        while (t.endsWith("/")) {
            t = t.substring(0, t.length() - 1);
        }
        return t;
    }
}
