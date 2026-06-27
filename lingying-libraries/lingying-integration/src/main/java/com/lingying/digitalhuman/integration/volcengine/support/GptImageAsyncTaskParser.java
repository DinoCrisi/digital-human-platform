package com.lingying.digitalhuman.integration.volcengine.support;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.lingying.digitalhuman.common.exception.BusinessException;

/**
 * 解析 gpt-image 异步任务提交与轮询响应（可单测，与 HTTP 解耦）。
 */
public final class GptImageAsyncTaskParser {

    public enum PollStatus {
        PENDING,
        SUCCESS,
        FAILURE
    }

    private GptImageAsyncTaskParser() {
    }

    public static String parseSubmitTaskId(String responseBody) {
        JSONObject root = JSON.parseObject(responseBody);
        if (root == null) {
            throw BusinessException.error("图片优化未返回任务编号");
        }
        String taskId = root.getString("task_id");
        if (StrUtil.isNotBlank(taskId)) {
            return taskId.trim();
        }
        Object data = root.get("data");
        if (data instanceof String dataStr && StrUtil.isNotBlank(dataStr)) {
            return dataStr.trim();
        }
        throw BusinessException.error("图片优化未返回任务编号");
    }

    public static PollStatus parsePollStatus(String responseBody) {
        JSONObject data = requireTaskData(responseBody);
        return mapPollStatus(data.getString("status"));
    }

    /** 日志用：返回网关原始 status 字段 */
    public static String peekRawPollStatus(String responseBody) {
        try {
            JSONObject data = requireTaskData(responseBody);
            return StrUtil.blankToDefault(data.getString("status"), "?");
        } catch (Exception ex) {
            return "?";
        }
    }

    private static PollStatus mapPollStatus(String rawStatus) {
        String status = StrUtil.nullToEmpty(rawStatus).trim().toUpperCase();
        return switch (status) {
            case "SUCCESS" -> PollStatus.SUCCESS;
            case "FAILURE" -> PollStatus.FAILURE;
            default -> PollStatus.PENDING;
        };
    }

    public static String parseFailReason(String responseBody) {
        JSONObject data = requireTaskData(responseBody);
        return StrUtil.blankToDefault(data.getString("fail_reason"), "图片优化失败");
    }

    /**
     * 返回可展示给用户的失败文案（不透传第三方原始 fail_reason）。
     */
    public static String userFailMessage() {
        return "图片优化失败，请稍后重试";
    }

    /**
     * 提取内层 OpenAI 风格结果 JSON，供 {@link GptImageEditResponseParser} 解析图片字节。
     */
    public static String extractResultPayloadJson(String responseBody) {
        JSONObject data = requireTaskData(responseBody);
        JSONObject result = data.getJSONObject("data");
        if (result == null) {
            throw BusinessException.error("图片优化未返回有效结果");
        }
        return result.toJSONString();
    }

    private static JSONObject requireTaskData(String responseBody) {
        JSONObject root = JSON.parseObject(responseBody);
        if (root == null) {
            throw BusinessException.error("图片优化未返回有效结果");
        }
        JSONObject data = root.getJSONObject("data");
        if (data == null) {
            throw BusinessException.error("图片优化未返回有效结果");
        }
        return data;
    }
}
