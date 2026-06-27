package com.lingying.digitalhuman.integration.ai.image;

import com.lingying.digitalhuman.common.enums.ImageAspectRatioEnum;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextToImageSizeResolverTest {

    private static final long MIN_PIXELS = 3_686_400L;

    @ParameterizedTest
    @CsvSource({
            "1:1, 1920, 1920",
            "16:9, 2560, 1440",
            "9:16, 1440, 2560"
    })
    void resolveSize_knownRatiosMeetMinPixels(String ratio, long expectedW, long expectedH) {
        String size = TextToImageSizeResolver.resolveSize(ratio, MIN_PIXELS);
        assertEquals(expectedW + "x" + expectedH, size);
        assertTrue(expectedW * expectedH >= MIN_PIXELS);
    }

    @Test
    void resolveSize_4x3_meetsMinPixels() {
        String size = TextToImageSizeResolver.resolveSize("4:3", MIN_PIXELS);
        String[] parts = size.split("x");
        long w = Long.parseLong(parts[0]);
        long h = Long.parseLong(parts[1]);
        assertTrue(w * h >= MIN_PIXELS);
        assertTrue(Math.abs(w * 3L - h * 4L) <= 4L, "width:height should approximate 4:3");
    }

    @Test
    void resolveSize_blankUsesDefaultSquare() {
        assertEquals("1920x1920", TextToImageSizeResolver.resolveSize(ImageAspectRatioEnum.defaultRatio(), MIN_PIXELS));
    }
}
