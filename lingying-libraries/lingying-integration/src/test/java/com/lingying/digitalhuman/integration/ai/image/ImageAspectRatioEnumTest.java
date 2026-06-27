package com.lingying.digitalhuman.integration.ai.image;

import com.lingying.digitalhuman.common.enums.ImageAspectRatioEnum;
import com.lingying.digitalhuman.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ImageAspectRatioEnumTest {

    @Test
    void fromCode_acceptsKnownRatios() {
        assertEquals(ImageAspectRatioEnum.SQUARE, ImageAspectRatioEnum.fromCode("1:1"));
        assertEquals(ImageAspectRatioEnum.LANDSCAPE_16_9, ImageAspectRatioEnum.fromCode("16:9"));
        assertEquals(ImageAspectRatioEnum.PORTRAIT_9_16, ImageAspectRatioEnum.fromCode("9:16"));
    }

    @Test
    void fromCode_blankUsesDefault() {
        assertEquals(ImageAspectRatioEnum.SQUARE, ImageAspectRatioEnum.fromCode(null));
        assertEquals(ImageAspectRatioEnum.SQUARE, ImageAspectRatioEnum.fromCode("  "));
    }

    @Test
    void fromCode_rejectsUnknown() {
        assertThrows(BusinessException.class, () -> ImageAspectRatioEnum.fromCode("21:9"));
    }
}
