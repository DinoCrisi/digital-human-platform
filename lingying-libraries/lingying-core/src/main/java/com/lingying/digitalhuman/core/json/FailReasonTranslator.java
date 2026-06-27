package com.lingying.digitalhuman.core.json;

import cn.hutool.core.util.StrUtil;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 将系统错误（第三方返回/异常信息）翻译为面向用户的可读原因。
 *
 * 约定：systemFailReason 保留原始输入，userReason 为可执行提示。
 */
public final class FailReasonTranslator {

    private static final String ARK_SENSITIVE_CODE = "InputTextSensitiveContentDetected";
    private static final String TASK_NOT_FOUND = "Task not found";

    private static final Pattern TECHNICAL_MARKERS = Pattern.compile(
            "(?i)(tts_failed|http=|status code \\d+|econnrefused|socket hang up|connect timed out|"
                    + "timed out|timeout|exception|error:|body=\\{|request id:|duix api|ffmpeg|"
                    + "flowlimitexceeded|file create failed|/code/data/|systemfailreason|"
                    + "generated audio too short|方舟 http|ark getasset)",
            Pattern.CASE_INSENSITIVE);

    private FailReasonTranslator() {
    }

    public static FailReasonPayload translateSystemReason(String systemFailReason) {
        return translateSystemReason(systemFailReason, inferDomain(systemFailReason));
    }

    public static FailReasonPayload translateSystemReason(String systemFailReason, FailReasonDomain domain) {
        FailReasonDomain effectiveDomain = domain != null ? domain : FailReasonDomain.GENERIC;
        if (StrUtil.isBlank(systemFailReason)) {
            return payload(defaultUserReason(effectiveDomain), "");
        }

        String raw = systemFailReason.trim();
        if ("success".equalsIgnoreCase(raw)) {
            return payload(defaultUserReason(effectiveDomain), raw);
        }

        FailReasonPayload special = matchSpecialRules(raw, effectiveDomain);
        if (special != null) {
            return special;
        }

        if (isAlreadyUserFriendly(raw)) {
            return payload(raw, raw);
        }

        return payload(defaultUserReason(effectiveDomain), raw);
    }

    public static FailReasonDomain inferDomain(String systemFailReason) {
        if (StrUtil.isBlank(systemFailReason)) {
            return FailReasonDomain.GENERIC;
        }
        String raw = systemFailReason.trim();
        String lower = raw.toLowerCase(Locale.ROOT);

        if (lower.contains("文生图") || lower.contains("text gen image")) {
            return FailReasonDomain.TEXT_GEN_IMAGE;
        }
        if (lower.contains("文案") || lower.contains("copywriting")) {
            return FailReasonDomain.COPYWRITING;
        }
        if (raw.startsWith("训练视频失败") || lower.contains("ffmpeg")) {
            return FailReasonDomain.TRAINING_VIDEO;
        }
        if (lower.contains("数字人") || lower.contains("方舟") || lower.contains("图生视频")
                || lower.contains("oss") || lower.contains("ark getasset")) {
            return FailReasonDomain.DIGITAL_HUMAN;
        }
        if (lower.contains("tts_failed") || lower.contains("task not found")
                || lower.contains("file create failed") || lower.contains("视频合成")) {
            return FailReasonDomain.VIDEO_PROJECT;
        }
        return FailReasonDomain.GENERIC;
    }

    public static boolean isTechnical(String text) {
        if (StrUtil.isBlank(text)) {
            return false;
        }
        if ("success".equalsIgnoreCase(text.trim())) {
            return true;
        }
        if (isAlreadyUserFriendly(text)) {
            return false;
        }
        return TECHNICAL_MARKERS.matcher(text).find();
    }

    static boolean isAlreadyUserFriendly(String raw) {
        if (StrUtil.isBlank(raw)) {
            return false;
        }
        if (TECHNICAL_MARKERS.matcher(raw).find()) {
            return false;
        }
        if (raw.contains("{") || raw.contains("}") || raw.contains("http://") || raw.contains("https://")) {
            return false;
        }
        // 短中文业务提示直接保留
        if (raw.length() <= 80 && containsCjk(raw) && !raw.contains("API") && !raw.contains("HTTP")) {
            return true;
        }
        return false;
    }

    private static FailReasonPayload matchSpecialRules(String raw, FailReasonDomain domain) {
        if (raw.contains(ARK_SENSITIVE_CODE)) {
            return payload(
                    "文案包含敏感信息，已被内容安全策略拦截。请修改文案后重试（避免联系方式、二维码/链接、引流词、辱骂/涉政涉黄等）。",
                    raw);
        }
        if (isOutputSensitive(raw)) {
            return payload("生成的视频内容疑似包含敏感信息，已被平台拦截。请更换素材或调整文案后重试。", raw);
        }
        if (raw.toLowerCase(Locale.ROOT).contains(TASK_NOT_FOUND.toLowerCase(Locale.ROOT))) {
            return payload("视频生成失败，请重试", raw);
        }
        if (raw.contains("未选择音色")) {
            return payload("请先选择音色", raw);
        }
        if (raw.contains("音色不可用或未训练完成")) {
            return payload("音色不可用或未训练完成，请更换音色后重试", raw);
        }
        if (raw.contains("数字人模型不存在") || raw.contains("无第三方数字人ID")
                || raw.contains("选择的数字人未完成生成")) {
            return payload("数字人尚未就绪，请等待生成完成或重新选择数字人", raw);
        }
        if (raw.contains("没有音频轨道") || raw.contains("音频轨道")) {
            return payload("训练视频中没有音频，请上传包含声音的视频后重试", raw);
        }
        if (raw.toLowerCase(Locale.ROOT).contains("generated audio too short")) {
            return payload("音频时长过短，请调整文案后重试", raw);
        }
        if (isRateLimited(raw)) {
            return payload("服务繁忙，请稍后重试", raw);
        }
        if (isRetryableInfrastructure(raw)) {
            return payload(defaultUserReason(domain), raw);
        }
        return null;
    }

    private static boolean isOutputSensitive(String raw) {
        String lower = raw.toLowerCase(Locale.ROOT);
        return lower.contains("output") && lower.contains("sensitive")
                || raw.contains("图生视频失败") && lower.contains("sensitive");
    }

    private static boolean isRateLimited(String raw) {
        String lower = raw.toLowerCase(Locale.ROOT);
        return lower.contains("flowlimitexceeded") || raw.contains("http=429");
    }

    private static boolean isRetryableInfrastructure(String raw) {
        String lower = raw.toLowerCase(Locale.ROOT);
        if (lower.startsWith("tts_failed:") || lower.contains("tts_failed")) {
            return true;
        }
        if (lower.contains("connect timed out") || lower.contains("timed out") || lower.contains("timeout")) {
            return true;
        }
        if (lower.contains("econnrefused") || lower.contains("socket hang up")) {
            return true;
        }
        if (lower.contains("status code 500") || raw.contains("http=500") || lower.contains("duix api http error")) {
            return true;
        }
        if (lower.contains("file create failed") || lower.contains("ffmpeg")) {
            return true;
        }
        if (raw.startsWith("训练视频失败：") || raw.startsWith("训练视频失败:")) {
            return true;
        }
        if (lower.contains("系统异常超过最大重试次数") || lower.contains("上传视频到 oss 失败")) {
            return true;
        }
        if (lower.contains("方舟 http") || lower.contains("ark getasset 失败")) {
            return true;
        }
        if (lower.contains("authenticationerror") || lower.contains("unauthorized")
                || lower.contains("api key") || lower.contains("http 401") || lower.contains("http 403")) {
            return true;
        }
        if (lower.contains(" 4") && (lower.contains("status code") || lower.contains("http="))) {
            return true;
        }
        return lower.contains("connect timed out");
    }

    private static String defaultUserReason(FailReasonDomain domain) {
        return switch (domain) {
            case VIDEO_PROJECT -> "视频生成失败，请稍后重试";
            case TRAINING_VIDEO -> "训练视频失败，请稍后重试";
            case DIGITAL_HUMAN -> "数字人生成失败，请稍后重试";
            case TEXT_GEN_IMAGE -> "文生图生成失败，请稍后重试";
            case COPYWRITING -> "文案生成失败，请稍后重试";
            case GENERIC -> "任务处理失败，请稍后重试";
        };
    }

    private static FailReasonPayload payload(String userReason, String systemFailReason) {
        return FailReasonPayload.builder()
                .userReason(userReason)
                .systemFailReason(systemFailReason)
                .build();
    }

    private static boolean containsCjk(String text) {
        for (int i = 0; i < text.length(); i++) {
            if (Character.UnicodeScript.of(text.charAt(i)) == Character.UnicodeScript.HAN) {
                return true;
            }
        }
        return false;
    }
}
