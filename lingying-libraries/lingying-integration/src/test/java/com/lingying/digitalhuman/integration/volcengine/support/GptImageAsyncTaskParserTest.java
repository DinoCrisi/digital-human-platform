package com.lingying.digitalhuman.integration.volcengine.support;

import com.lingying.digitalhuman.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GptImageAsyncTaskParserTest {

    @Test
    void parseSubmitTaskId_shouldReadTaskIdField() {
        assertEquals("abc123", GptImageAsyncTaskParser.parseSubmitTaskId("{\"task_id\":\"abc123\"}"));
    }

    @Test
    void parseSubmitTaskId_shouldReadWrappedDataField() {
        assertEquals("task-1", GptImageAsyncTaskParser.parseSubmitTaskId(
                "{\"code\":\"success\",\"message\":\"\",\"data\":\"task-1\"}"));
    }

    @Test
    void parsePollStatus_shouldDetectSuccess() {
        String json = """
                {"code":"success","data":{"status":"SUCCESS","data":{"data":[{"url":"https://x/a.png"}]}}}
                """;
        assertEquals(GptImageAsyncTaskParser.PollStatus.SUCCESS, GptImageAsyncTaskParser.parsePollStatus(json));
    }

    @Test
    void parsePollStatus_shouldTreatNotStartAsPending() {
        String json = """
                {"code":"success","data":{"status":"NOT_START"}}
                """;
        assertEquals(GptImageAsyncTaskParser.PollStatus.PENDING, GptImageAsyncTaskParser.parsePollStatus(json));
    }

    @Test
    void extractResultPayloadJson_shouldReturnInnerOpenAiPayload() {
        String json = """
                {"code":"success","data":{"status":"SUCCESS","data":{"data":[{"url":"https://x/a.png"}],"model":"gpt-image-2"}}}
                """;
        String payload = GptImageAsyncTaskParser.extractResultPayloadJson(json);
        assertEquals("https://x/a.png",
                com.alibaba.fastjson.JSON.parseObject(payload).getJSONArray("data").getJSONObject(0).getString("url"));
    }

    @Test
    void parseSubmitTaskId_shouldRejectMissingTaskId() {
        assertThrows(BusinessException.class,
                () -> GptImageAsyncTaskParser.parseSubmitTaskId("{\"code\":\"success\"}"));
    }

    @Test
    void parsePollStatus_shouldDetectFailure() {
        String json = """
                {"code":"success","data":{"status":"FAILURE","fail_reason":"quota exceeded"}}
                """;
        assertEquals(GptImageAsyncTaskParser.PollStatus.FAILURE, GptImageAsyncTaskParser.parsePollStatus(json));
        assertEquals("quota exceeded", GptImageAsyncTaskParser.parseFailReason(json));
    }

    @Test
    void userFailMessage_shouldNotExposeRawReason() {
        assertEquals("图片优化失败，请稍后重试", GptImageAsyncTaskParser.userFailMessage());
    }
}
