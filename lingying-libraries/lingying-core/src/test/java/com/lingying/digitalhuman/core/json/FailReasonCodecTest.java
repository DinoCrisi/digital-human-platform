package com.lingying.digitalhuman.core.json;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FailReasonCodecTest {

    @Test
    void fromAny_plainText_shouldFallbackToBothReasons() {
        FailReasonPayload p = FailReasonCodec.fromAny("第三方任务失败");
        assertEquals("第三方任务失败", p.getUserReason());
        assertEquals("第三方任务失败", p.getSystemFailReason());
    }

    @Test
    void fromAny_json_shouldParseUserAndSystemReasons() {
        String json = "{\"userReason\":\"用户可读\",\"systemFailReason\":\"原始错误\"}";
        FailReasonPayload p = FailReasonCodec.fromAny(json);
        assertEquals("用户可读", p.getUserReason());
        assertEquals("原始错误", p.getSystemFailReason());
    }

    @Test
    void resolveUserReason_shouldReturnUserReasonWhenJsonAlreadyFriendly() {
        String json = "{\"userReason\":\"给用户看的\",\"systemFailReason\":\"for dev\"}";
        assertEquals("给用户看的", FailReasonCodec.resolveUserReason(json));
    }

    @Test
    void resolveUserReason_plainTextTechnical_shouldReturnFriendlyMessage() {
        assertEquals("视频生成失败，请稍后重试",
                FailReasonCodec.resolveUserReason("tts_failed: socket hang up"));
    }

    @Test
    void resolveUserReason_plainTextArkSensitive_shouldReturnFriendlyMessage() {
        String plain = "方舟 HTTP 请求失败 http=400 body={\"error\":{\"code\":\"InputTextSensitiveContentDetected\"}}";
        assertTrue(FailReasonCodec.resolveUserReason(plain).contains("敏感"));
    }

    @Test
    void resolveUserReason_legacyJsonSameTechnicalReason_shouldRetranslate() {
        String json = "{\"systemFailReason\":\"Connect timed out\",\"userReason\":\"Connect timed out\"}";
        assertEquals("任务处理失败，请稍后重试", FailReasonCodec.resolveUserReason(json));
    }

    @Test
    void toJson_shouldTruncateUserAndSystemReasonsTo200Chars() {
        String longText = "a".repeat(250);
        String json = FailReasonCodec.toJson(longText, longText);
        FailReasonPayload payload = FailReasonCodec.fromAny(json);
        assertEquals(200, payload.getUserReason().length());
        assertEquals(200, payload.getSystemFailReason().length());
    }
}
