package com.lingying.digitalhuman.integration.volcengine.support;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.lingying.digitalhuman.common.exception.BusinessException;

import java.util.Base64;

/**
 * 解析 gpt-image edits 响应（可单测，与 HTTP 下载解耦）。
 */
public final class GptImageEditResponseParser {

    @FunctionalInterface
    public interface ResultUrlFetcher {
        byte[] fetch(String resultUrl);
    }

    private GptImageEditResponseParser() {
    }

    public static byte[] parseImageBytes(String responseBody,
                                         GptImageSourceUrlValidator validator,
                                         ResultUrlFetcher resultUrlFetcher) {
        JSONObject root = JSON.parseObject(responseBody);
        JSONArray data = root.getJSONArray("data");
        if (data == null || data.isEmpty()) {
            throw BusinessException.error("图片优化未返回有效结果");
        }
        JSONObject first = data.getJSONObject(0);
        String b64 = first.getString("b64_json");
        if (StrUtil.isNotBlank(b64)) {
            return Base64.getDecoder().decode(b64);
        }
        String url = first.getString("url");
        if (StrUtil.isBlank(url)) {
            throw BusinessException.error("图片优化未返回有效结果");
        }
        String trimmedUrl = url.trim();
        validator.assertAllowedResultUrl(trimmedUrl);
        if (resultUrlFetcher == null) {
            throw BusinessException.error("图片优化未返回有效结果");
        }
        byte[] bytes = resultUrlFetcher.fetch(trimmedUrl);
        if (bytes == null || bytes.length == 0) {
            throw BusinessException.error("图片优化未返回有效结果");
        }
        return bytes;
    }

    public static String sanitizeHttpError(Exception e) {
        String message = e.getMessage();
        if (message == null) {
            return "request failed";
        }
        if (message.startsWith("HTTP ")) {
            int bodyIdx = message.indexOf(" body=");
            return bodyIdx > 0 ? message.substring(0, bodyIdx) : message;
        }
        return "request failed";
    }
}
