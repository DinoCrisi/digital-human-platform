package com.lingying.digitalhuman.integration.volcengine;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.integration.aliyun.OssService;
import com.lingying.digitalhuman.integration.http.LimitedInputStream;
import com.lingying.digitalhuman.integration.http.VolcPooledHttpClient;
import com.lingying.digitalhuman.integration.volcengine.config.GptImageProperties;
import com.lingying.digitalhuman.integration.volcengine.support.GptImageApiUrls;
import com.lingying.digitalhuman.integration.volcengine.support.GptImageSourceInputEncoder;
import com.lingying.digitalhuman.integration.volcengine.support.GptImageAsyncTaskParser;
import com.lingying.digitalhuman.integration.volcengine.support.GptImageEditResponseParser;
import com.lingying.digitalhuman.integration.volcengine.support.GptImageSourceUrlValidator;
import jakarta.annotation.Resource;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * gpt-image-2 图片优化客户端（异步：generations 提交 + tasks 轮询）。
 */
@Slf4j
@Component
public class GptImageEditClient {

    @Resource
    private GptImageProperties properties;

    @Resource
    private GptImageSourceUrlValidator sourceUrlValidator;

    @Resource
    private OssService ossService;

    public OptimizeResult optimizeImage(String sourceImgUrl, String prompt, String size, String quality, String responseFormat) {
        if (!Boolean.TRUE.equals(properties.getEnabled())) {
            throw BusinessException.error("图片优化能力未开启");
        }
        if (StrUtil.isBlank(properties.getApiKey())) {
            throw BusinessException.error("图片优化服务未配置，请联系管理员");
        }
        sourceUrlValidator.assertAllowedSourceUrl(sourceImgUrl);
        try {
            String taskId = submitAsyncTask(sourceImgUrl, prompt, size, quality, responseFormat);
            log.info(">>>> gpt-image 异步任务已提交, taskId={}", taskId);
            String resultPayload = pollUntilFinished(taskId);
            return toOptimizeResult(GptImageEditResponseParser.parseImageBytes(
                    resultPayload, sourceUrlValidator, this::downloadResultImage));
        } catch (BusinessException ex) {
            throw ex;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw BusinessException.error("图片优化已取消，请稍后重试");
        } catch (Exception e) {
            log.warn(">>>> gpt-image 异步调用失败, baseUrl={}, exType={}, detail={}",
                    properties.getBaseUrl(), e.getClass().getSimpleName(),
                    GptImageEditResponseParser.sanitizeHttpErrorForLog(e), e);
            throw BusinessException.error("图片优化服务暂不可用，请稍后重试");
        }
    }

    private String submitAsyncTask(String sourceImgUrl, String prompt,
                                   String size, String quality, String responseFormat) throws IOException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("prompt", prompt);
        body.put("model", properties.getModel());
        body.put("size", size);
        body.put("quality", quality);
        body.put("response_format", responseFormat);
        body.put("image", resolveImageInput(sourceImgUrl));
        body.put("n", 1);
        byte[] jsonBytes = JSON.toJSONString(body).getBytes(StandardCharsets.UTF_8);
        log.info(">>>> gpt-image 准备提交, endpoint={}, bodyBytes={}", properties.getBaseUrl(), jsonBytes.length);
        String endpoint = GptImageApiUrls.generationsSubmitUrl(properties.getBaseUrl());
        int maxRetries = networkRetryLimit();
        String responseBody = VolcPooledHttpClient.post(
                endpoint,
                jsonBytes,
                authJsonHeaders(),
                properties.getConnectTimeoutMs(),
                properties.getReadTimeoutMs(),
                maxRetries);
        return GptImageAsyncTaskParser.parseSubmitTaskId(responseBody);
    }

    /**
     * 源图统一编码为 data URI（t8star 对裸 base64 / URL 透传会报 invalid base64 format）。
     */
    private String resolveImageInput(String sourceImgUrl) {
        String trimmed = sourceImgUrl.trim();
        if (trimmed.regionMatches(true, 0, "data:image/", 0, "data:image/".length())) {
            return trimmed;
        }
        int maxBytes = properties.getSourceMaxBytes() == null ? 10 * 1024 * 1024 : properties.getSourceMaxBytes();
        try {
            byte[] bytes = loadSourceImageBytes(trimmed);
            if (bytes.length == 0 || bytes.length > maxBytes) {
                throw BusinessException.error("源图片地址不合法或不可访问");
            }
            log.info(">>>> gpt-image 源图已加载, bytes={}, url={}", bytes.length, abbreviateUrl(trimmed));
            return GptImageSourceInputEncoder.toDataUri(bytes, trimmed);
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn(">>>> 源图加载失败, url={}", abbreviateUrl(trimmed), ex);
            throw BusinessException.error("源图片地址不合法或不可访问");
        }
    }

    private byte[] loadSourceImageBytes(String sourceImgUrl) {
        if (sourceUrlValidator.isOwnBucketUrl(sourceImgUrl)) {
            try {
                byte[] bytes = ossService.downloadOwnBucketUrlBytes(sourceImgUrl);
                if (bytes.length > 0) {
                    log.info(">>>> gpt-image 源图由 OSS SDK 加载, bytes={}", bytes.length);
                    return bytes;
                }
            } catch (Exception ex) {
                log.warn(">>>> 本 OSS 源图 SDK 下载失败，回退 HTTPS 拉取, url={}", abbreviateUrl(sourceImgUrl), ex);
            }
        }
        log.info(">>>> gpt-image 源图走 HTTPS 下载, url={}", abbreviateUrl(sourceImgUrl));
        return downloadSourceHttpBytes(sourceImgUrl);
    }

    private String pollUntilFinished(String taskId) throws IOException, InterruptedException {
        long pollIntervalMs = properties.getPollIntervalMs() == null ? 3000L : properties.getPollIntervalMs();
        long pollMaxWaitMs = properties.getPollMaxWaitMs() == null
                ? GptImageProperties.TEN_MINUTES_MS : properties.getPollMaxWaitMs();
        int pollReadTimeoutMs = properties.getPollReadTimeoutMs() == null
                ? 60_000 : properties.getPollReadTimeoutMs();
        int maxRetries = networkRetryLimit();
        long interval = Math.max(pollIntervalMs, 500L);
        long startedAt = System.currentTimeMillis();
        long deadline = startedAt + Math.max(pollMaxWaitMs, interval);
        String endpoint = GptImageApiUrls.taskQueryUrl(properties.getBaseUrl(), taskId);
        while (System.currentTimeMillis() < deadline) {
            long elapsedMs = System.currentTimeMillis() - startedAt;
            try {
                String responseBody = VolcPooledHttpClient.get(
                        endpoint,
                        authJsonHeaders(),
                        properties.getConnectTimeoutMs(),
                        pollReadTimeoutMs,
                        maxRetries);
                String rawStatus = GptImageAsyncTaskParser.peekRawPollStatus(responseBody);
                GptImageAsyncTaskParser.PollStatus status = GptImageAsyncTaskParser.parsePollStatus(responseBody);
                log.info(">>>> gpt-image 轮询, taskId={}, status={}, elapsedMs={}", taskId, rawStatus, elapsedMs);
                if (status == GptImageAsyncTaskParser.PollStatus.SUCCESS) {
                    return GptImageAsyncTaskParser.extractResultPayloadJson(responseBody);
                }
                if (status == GptImageAsyncTaskParser.PollStatus.FAILURE) {
                    String rawReason = GptImageAsyncTaskParser.parseFailReason(responseBody);
                    log.warn(">>>> gpt-image 异步任务失败, taskId={}, failReason={}", taskId,
                            abbreviateReason(rawReason));
                    throw BusinessException.error(GptImageAsyncTaskParser.userFailMessage());
                }
            } catch (IOException ex) {
                log.warn(">>>> gpt-image 轮询请求失败, taskId={}, elapsedMs={}, 将继续轮询: {}",
                        taskId, elapsedMs, GptImageEditResponseParser.sanitizeHttpErrorForLog(ex));
            }
            Thread.sleep(interval);
        }
        log.warn(">>>> gpt-image 轮询超时, taskId={}, pollMaxWaitMs={}", taskId, pollMaxWaitMs);
        throw BusinessException.error("图片优化超时，请稍后重试");
    }

    private int networkRetryLimit() {
        Integer limit = properties.getMaxNetworkRetries();
        return limit == null ? 5 : Math.max(limit, 0);
    }

    private Map<String, String> authJsonHeaders() {
        return VolcPooledHttpClient.headers(
                "Authorization", "Bearer " + properties.getApiKey(),
                "Content-Type", "application/json");
    }

    private OptimizeResult toOptimizeResult(byte[] imageBytes) {
        OptimizeResult result = new OptimizeResult();
        result.setImageBytes(imageBytes);
        return result;
    }

    private byte[] downloadResultImage(String resultUrl) {
        sourceUrlValidator.assertAllowedResultUrl(resultUrl);
        return downloadGuardedHttpBytes(resultUrl, "图片优化未返回有效结果");
    }

    private byte[] downloadSourceHttpBytes(String url) {
        return downloadGuardedHttpBytes(url, "源图片地址不合法或不可访问");
    }

    private byte[] downloadGuardedHttpBytes(String url, String failMessage) {
        int maxBytes = properties.getSourceMaxBytes() == null ? 10 * 1024 * 1024 : properties.getSourceMaxBytes();
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            VolcPooledHttpClient.downloadWithoutRedirect(url, null,
                    properties.getConnectTimeoutMs(), properties.getReadTimeoutMs(),
                    (inputStream, contentLength) -> {
                        if (contentLength > maxBytes) {
                            throw new IOException("image too large");
                        }
                        try (InputStream limited = new LimitedInputStream(inputStream, maxBytes)) {
                            limited.transferTo(out);
                        }
                    });
            byte[] bytes = out.toByteArray();
            if (bytes.length == 0) {
                throw BusinessException.error(failMessage);
            }
            return bytes;
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw BusinessException.error(failMessage);
        }
    }

    private static String abbreviateUrl(String url) {
        if (StrUtil.isBlank(url)) {
            return "";
        }
        int queryIdx = url.indexOf('?');
        return queryIdx > 0 ? url.substring(0, queryIdx) + "?..." : url;
    }

    private static String abbreviateReason(String reason) {
        if (reason == null) {
            return "";
        }
        String trimmed = reason.trim();
        return trimmed.length() <= 200 ? trimmed : trimmed.substring(0, 200) + "...";
    }

    @Data
    public static class OptimizeResult {
        private byte[] imageBytes;
    }
}
