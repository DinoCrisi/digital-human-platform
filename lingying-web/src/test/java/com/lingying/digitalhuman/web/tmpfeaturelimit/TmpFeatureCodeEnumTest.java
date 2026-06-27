package com.lingying.digitalhuman.web.tmpfeaturelimit;

import com.lingying.digitalhuman.common.enums.TmpFeatureCodeEnum;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TmpFeatureCodeEnumTest {

    @Test
    void values_shouldContainAtLeastEightFeatures() {
        // 新功能会持续增加 feature code，这里不应硬编码固定数量，避免无意义的回归失败
        assertTrue(TmpFeatureCodeEnum.values().length >= 8);
    }

    @Test
    void fromCode_shouldResolveLabel() {
        TmpFeatureCodeEnum e = TmpFeatureCodeEnum.fromCode("GEN_VIDEO_FAST");
        assertEquals("快速视频创作", e.getLabel());
    }

    @Test
    void fromCode_shouldThrowOnNull() {
        assertThrows(IllegalArgumentException.class, () -> TmpFeatureCodeEnum.fromCode(null));
    }

    @Test
    void fromCode_shouldThrowOnUnknownCode() {
        assertThrows(IllegalArgumentException.class, () -> TmpFeatureCodeEnum.fromCode("NOT_EXISTS"));
    }
}

