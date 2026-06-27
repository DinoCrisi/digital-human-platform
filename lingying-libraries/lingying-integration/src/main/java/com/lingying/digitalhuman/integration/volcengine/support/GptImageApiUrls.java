package com.lingying.digitalhuman.integration.volcengine.support;

import cn.hutool.core.util.StrUtil;

/**
 * gpt-image 异步 API 路径拼接（base-url 仅含网关域名，路径后缀在此统一维护）。
 */
public final class GptImageApiUrls {

    public static final String GENERATIONS_PATH = "/v1/images/generations";

    public static final String TASKS_PATH_PREFIX = "/v1/images/tasks/";

    private GptImageApiUrls() {
    }

    /**
     * POST 提交异步任务：{@code {base}/v1/images/generations?async=true}
     */
    public static String generationsSubmitUrl(String baseUrl) {
        return normalizeBaseUrl(baseUrl) + GENERATIONS_PATH + "?async=true";
    }

    /**
     * GET 查询任务：{@code {base}/v1/images/tasks/{task_id}}
     */
    public static String taskQueryUrl(String baseUrl, String taskId) {
        if (StrUtil.isBlank(taskId)) {
            throw new IllegalArgumentException("taskId is blank");
        }
        return normalizeBaseUrl(baseUrl) + TASKS_PATH_PREFIX + taskId.trim();
    }

    static String normalizeBaseUrl(String baseUrl) {
        if (StrUtil.isBlank(baseUrl)) {
            return "";
        }
        String base = baseUrl.trim().replaceAll("/+$", "");
        if (base.endsWith(GENERATIONS_PATH)) {
            return base.substring(0, base.length() - GENERATIONS_PATH.length()).replaceAll("/+$", "");
        }
        if (base.endsWith(TASKS_PATH_PREFIX.substring(0, TASKS_PATH_PREFIX.length() - 1))) {
            int idx = base.lastIndexOf("/v1/images/tasks");
            if (idx > 0) {
                return base.substring(0, idx).replaceAll("/+$", "");
            }
        }
        if (base.endsWith("/v1/images")) {
            return base.substring(0, base.length() - "/v1/images".length()).replaceAll("/+$", "");
        }
        return base;
    }
}
