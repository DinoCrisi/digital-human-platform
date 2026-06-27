package com.lingying.digitalhuman.integration.volcengine.support;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GptImageApiUrlsTest {

    @Test
    void generationsSubmitUrl_shouldAppendPathAndAsyncQuery() {
        assertEquals("https://ai.t8star.org/v1/images/generations?async=true",
                GptImageApiUrls.generationsSubmitUrl("https://ai.t8star.org"));
        assertEquals("https://ai.t8star.org/v1/images/generations?async=true",
                GptImageApiUrls.generationsSubmitUrl("https://ai.t8star.org/"));
    }

    @Test
    void taskQueryUrl_shouldAppendTasksPath() {
        assertEquals("https://ai.t8star.org/v1/images/tasks/abc123",
                GptImageApiUrls.taskQueryUrl("https://ai.t8star.org", "abc123"));
    }

    @Test
    void normalizeBaseUrl_shouldStripAccidentalApiPathSuffix() {
        assertEquals("https://ai.t8star.org/v1/images/generations?async=true",
                GptImageApiUrls.generationsSubmitUrl("https://ai.t8star.org/v1/images/generations"));
    }
}
