package com.lingying.digitalhuman.integration.utils;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MediaUrlClassifierTest {

    @Test
    void isVolcTemporaryUrl_shouldDetectTosSignedUrl() {
        String url = "https://${API_KEY:please-set-me}/doubao-seedance-2-0/a.mp4?X-Tos-Algorithm=TOS4-HMAC-SHA256";
        assertTrue(MediaUrlClassifier.isVolcTemporaryUrl(url));
    }

    @Test
    void isOwnOssUrl_shouldMatchVirtualHost() {
        String url = "https://my-bucket.oss-cn-hangzhou.aliyuncs.com/lingying/video.mp4";
        assertTrue(MediaUrlClassifier.isOwnOssUrl(url, "my-bucket", "oss-cn-hangzhou.aliyuncs.com"));
    }

    @Test
    void isOwnOssUrl_shouldRejectVolcUrl() {
        String url = "https://${API_KEY:please-set-me}/doubao-seedance-2-0/a.mp4";
        assertFalse(MediaUrlClassifier.isOwnOssUrl(url, "my-bucket", "oss-cn-hangzhou.aliyuncs.com"));
    }
}
