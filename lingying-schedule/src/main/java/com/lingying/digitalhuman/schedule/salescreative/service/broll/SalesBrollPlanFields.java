package com.lingying.digitalhuman.schedule.salescreative.service.broll;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * 空镜规划 JSON 字段读写（videoPrompt 为主，兼容历史 imagePrompt）。
 */
public final class SalesBrollPlanFields {

    public static final String VIDEO_PROMPT = "videoPrompt";
    /** @deprecated 规划 JSON 历史字段，读取时兼容 */
    public static final String LEGACY_IMAGE_PROMPT = "imagePrompt";

    private SalesBrollPlanFields() {
    }

    public static String readVideoPrompt(JsonNode node) {
        if (node == null || node.isMissingNode()) {
            return "";
        }
        String prompt = node.path(VIDEO_PROMPT).asText("");
        if (StrUtil.isBlank(prompt)) {
            prompt = node.path(LEGACY_IMAGE_PROMPT).asText("");
        }
        return prompt == null ? "" : prompt.trim();
    }

    public static void writeVideoPrompt(ObjectNode node, String prompt) {
        if (node == null) {
            return;
        }
        node.put(VIDEO_PROMPT, prompt);
        node.remove(LEGACY_IMAGE_PROMPT);
    }
}
