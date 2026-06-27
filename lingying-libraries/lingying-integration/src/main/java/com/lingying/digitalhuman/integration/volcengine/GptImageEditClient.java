package com.lingying.digitalhuman.integration.volcengine;

import cn.hutool.core.util.StrUtil;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.integration.http.LimitedInputStream;
import com.lingying.digitalhuman.integration.http.VolcPooledHttpClient;
import com.lingying.digitalhuman.integration.aliyun.OssService;
import com.lingying.digitalhuman.integration.volcengine.config.GptImageProperties;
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
import java.util.Optional;
import java.util.UUID;

/**
 * gpt-image-2 图片编辑客户端。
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
        byte[] sourceBytes = downloadSourceImage(sourceImgUrl);
        String boundary = "----LingyingBoundary" + UUID.randomUUID().toString().replace("-", "");
        byte[] body = buildMultipartBody(boundary, sourceImgUrl, sourceBytes, prompt, size, quality, responseFormat);
        String endpoint = properties.getBaseUrl().replaceAll("/+$", "") + "/v1/images/edits";
        try {
            String responseBody = VolcPooledHttpClient.post(
                    endpoint,
                    body,
                    VolcPooledHttpClient.headers(
                            "Authorization", "Bearer " + properties.getApiKey(),
                            "Content-Type", "multipart/form-data; boundary=" + boundary
                    ),
                    properties.getConnectTimeoutMs(),
                    properties.getReadTimeoutMs());
            return toOptimizeResult(GptImageEditResponseParser.parseImageBytes(
                    responseBody, sourceUrlValidator, this::downloadResultImage));
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception e) {
            log.warn(">>>> gpt-image-2 调用失败, endpoint={}, reason={}", endpoint,
                    GptImageEditResponseParser.sanitizeHttpError(e));
            throw BusinessException.error("图片优化服务暂不可用，请稍后重试");
        }
    }

    private OptimizeResult toOptimizeResult(byte[] imageBytes) {
        OptimizeResult result = new OptimizeResult();
        result.setImageBytes(imageBytes);
        return result;
    }

    private byte[] downloadSourceImage(String sourceImgUrl) {
        int maxBytes = properties.getSourceMaxBytes() == null ? 10 * 1024 * 1024 : properties.getSourceMaxBytes();
        Optional<byte[]> ownBucketBytes = tryDownloadOwnBucketBytes(sourceImgUrl, maxBytes);
        if (ownBucketBytes.isPresent()) {
            return ownBucketBytes.get();
        }
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            VolcPooledHttpClient.downloadWithoutRedirect(sourceImgUrl, null,
                    properties.getConnectTimeoutMs(), properties.getReadTimeoutMs(),
                    (inputStream, contentLength) -> {
                        if (contentLength > maxBytes) {
                            throw new IOException("source image too large");
                        }
                        try (InputStream limited = new LimitedInputStream(inputStream, maxBytes)) {
                            limited.transferTo(out);
                        }
                    });
            byte[] bytes = out.toByteArray();
            if (bytes.length == 0) {
                throw BusinessException.error("源图片地址不合法或不可访问");
            }
            return bytes;
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw BusinessException.error("源图片地址不合法或不可访问");
        }
    }

    private byte[] downloadResultImage(String resultUrl) {
        sourceUrlValidator.assertAllowedResultUrl(resultUrl);
        return downloadGuardedHttpBytes(resultUrl);
    }

    private byte[] downloadGuardedHttpBytes(String url) {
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
                throw BusinessException.error("图片优化未返回有效结果");
            }
            return bytes;
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw BusinessException.error("图片优化未返回有效结果");
        }
    }

    private Optional<byte[]> tryDownloadOwnBucketBytes(String sourceImgUrl, int maxBytes) {
        if (!sourceUrlValidator.isOwnBucketUrl(sourceImgUrl)) {
            return Optional.empty();
        }
        try {
            byte[] bytes = ossService.downloadOwnBucketUrlBytes(sourceImgUrl);
            if (bytes.length == 0 || bytes.length > maxBytes) {
                throw BusinessException.error("源图片地址不合法或不可访问");
            }
            return Optional.of(bytes);
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw BusinessException.error("源图片地址不合法或不可访问");
        }
    }

    private byte[] buildMultipartBody(String boundary, String sourceImgUrl, byte[] sourceBytes, String prompt,
                                      String size, String quality, String responseFormat) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writePart(out, boundary, "model", properties.getModel());
        writePart(out, boundary, "prompt", prompt);
        writePart(out, boundary, "size", size);
        writePart(out, boundary, "quality", quality);
        writePart(out, boundary, "response_format", responseFormat);
        String fileName = resolveFileName(sourceImgUrl);
        String contentType = resolveContentType(fileName);
        out.writeBytes(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
        out.writeBytes(("Content-Disposition: form-data; name=\"image\"; filename=\"" + fileName + "\"\r\n")
                .getBytes(StandardCharsets.UTF_8));
        out.writeBytes(("Content-Type: " + contentType + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        out.writeBytes(sourceBytes);
        out.writeBytes("\r\n".getBytes(StandardCharsets.UTF_8));
        out.writeBytes(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        return out.toByteArray();
    }

    private void writePart(ByteArrayOutputStream out, String boundary, String field, String value) {
        out.writeBytes(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
        out.writeBytes(("Content-Disposition: form-data; name=\"" + field + "\"\r\n\r\n")
                .getBytes(StandardCharsets.UTF_8));
        out.writeBytes(StrUtil.nullToEmpty(value).getBytes(StandardCharsets.UTF_8));
        out.writeBytes("\r\n".getBytes(StandardCharsets.UTF_8));
    }

    private String resolveFileName(String sourceImgUrl) {
        String lower = StrUtil.nullToEmpty(sourceImgUrl).toLowerCase();
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
            return "source.jpg";
        }
        if (lower.endsWith(".webp")) {
            return "source.webp";
        }
        return "source.png";
    }

    private String resolveContentType(String fileName) {
        if (fileName.endsWith(".jpg") || fileName.endsWith(".jpeg")) {
            return "image/jpeg";
        }
        if (fileName.endsWith(".webp")) {
            return "image/webp";
        }
        return "image/png";
    }

    @Data
    public static class OptimizeResult {
        private byte[] imageBytes;
    }
}
