package com.lingying.digitalhuman.core.json;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FailReasonTranslatorTest {

    @Test
    void translateSystemReason_shouldDetectArkSensitiveContent() {
        String sys = "方舟 HTTP 请求失败 http=400 body={\"error\":{\"code\":\"InputTextSensitiveContentDetected\",\"message\":\"The request failed because the input text may contain sensitive information. Request id: 0217...\",\"type\":\"BadRequest\"}}";
        FailReasonPayload p = FailReasonTranslator.translateSystemReason(sys);
        assertTrue(p.getUserReason().contains("敏感"));
        assertEquals(sys, p.getSystemFailReason());
    }

    @Test
    void translateSystemReason_shouldDetectArkOutputSensitiveContent() {
        String sys = "图生视频失败: The request failed because the output video may contain sensitive information. Request id: 0217...";
        FailReasonPayload p = FailReasonTranslator.translateSystemReason(sys);
        assertTrue(p.getUserReason().contains("敏感"));
        assertEquals(sys, p.getSystemFailReason());
    }

    @Test
    void translateSystemReason_videoTtsFailed_shouldRetryLater() {
        String sys = "tts_failed: connect ECONNREFUSED 127.0.0.1:18190";
        FailReasonPayload p = FailReasonTranslator.translateSystemReason(sys, FailReasonDomain.VIDEO_PROJECT);
        assertEquals("视频生成失败，请稍后重试", p.getUserReason());
    }

    @Test
    void translateSystemReason_connectTimedOut_training_shouldRetryLater() {
        FailReasonPayload p = FailReasonTranslator.translateSystemReason("Connect timed out", FailReasonDomain.TRAINING_VIDEO);
        assertEquals("训练视频失败，请稍后重试", p.getUserReason());
    }

    @Test
    void translateSystemReason_taskNotFound_shouldRetry() {
        FailReasonPayload p = FailReasonTranslator.translateSystemReason("Task not found");
        assertEquals("视频生成失败，请重试", p.getUserReason());
    }

    @Test
    void translateSystemReason_audioTooShort_shouldAskAdjustScript() {
        String sys = "tts_failed: Generated audio too short (1920ms)";
        FailReasonPayload p = FailReasonTranslator.translateSystemReason(sys, FailReasonDomain.VIDEO_PROJECT);
        assertEquals("音频时长过短，请调整文案后重试", p.getUserReason());
    }

    @Test
    void translateSystemReason_userFriendlyChinese_shouldPreserve() {
        String sys = "未选择音色";
        FailReasonPayload p = FailReasonTranslator.translateSystemReason(sys);
        assertEquals("请先选择音色", p.getUserReason());
    }

    @Test
    void translateSystemReason_digitalHumanModelMissing_shouldUserFriendly() {
        String sys = "{\"systemFailReason\":\"数字人模型不存在，请检查模型ID是否正确\",\"userReason\":\"数字人模型不存在，请检查模型ID是否正确\"}";
        FailReasonPayload p = FailReasonTranslator.translateSystemReason("数字人模型不存在，请检查模型ID是否正确");
        assertTrue(p.getUserReason().contains("数字人"));
        assertFalse(p.getUserReason().contains("模型ID"));
    }

    @Test
    void translateSystemReason_rateLimit_shouldBusyMessage() {
        String sys = "Ark GetAsset 失败 http=429 body={\"ResponseMetadata\":{\"Error\":{\"Code\":\"FlowLimitExceeded\"}}}";
        FailReasonPayload p = FailReasonTranslator.translateSystemReason(sys, FailReasonDomain.DIGITAL_HUMAN);
        assertEquals("服务繁忙，请稍后重试", p.getUserReason());
    }

    @Test
    void translateSystemReason_duixFfmpegError_shouldTrainingRetry() {
        String sys = "训练视频失败：Duix API HTTP Error: 500 - {\"message\":\"FFmpeg not found: /usr/local/bin/ffmpeg\"}";
        FailReasonPayload p = FailReasonTranslator.translateSystemReason(sys, FailReasonDomain.TRAINING_VIDEO);
        assertEquals("训练视频失败，请稍后重试", p.getUserReason());
    }

    @Test
    void translateSystemReason_genericTechnical_shouldUseDomainDefault() {
        FailReasonPayload p = FailReasonTranslator.translateSystemReason("video synthesis crashed unexpectedly",
                FailReasonDomain.VIDEO_PROJECT);
        assertEquals("视频生成失败，请稍后重试", p.getUserReason());
    }
}
