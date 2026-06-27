package com.lingying.digitalhuman.integration.volcengine.portable;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PortableTextToImageServiceTest {

    @Test
    void normalizeImageSize_scalesUpWhilePreservingRatio() {
        assertEquals("2560x1440", PortableTextToImageService.normalizeImageSize("1280x720"));
    }

    @Test
    void normalizeImageSize_keepsValidSize() {
        assertEquals("1920x1920", PortableTextToImageService.normalizeImageSize("1920x1920"));
    }

    @Test
    void normalizeImageSize_portraitRatioPreserved() {
        String normalized = PortableTextToImageService.normalizeImageSize("720x1280");
        String[] parts = normalized.split("x");
        long w = Long.parseLong(parts[0]);
        long h = Long.parseLong(parts[1]);
        assertTrue(w * h >= 3_686_400L);
        assertEquals(w * 16, h * 9, "should preserve 9:16 ratio after upscale");
    }
}
