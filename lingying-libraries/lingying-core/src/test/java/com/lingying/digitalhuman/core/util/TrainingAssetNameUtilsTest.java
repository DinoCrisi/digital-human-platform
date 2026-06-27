package com.lingying.digitalhuman.core.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TrainingAssetNameUtilsTest {

    @Test
    void buildOriginalVoiceName_stripsOnlyRandomSuffix() {
        assertEquals("黄金微针_260530161724原声",
                TrainingAssetNameUtils.buildOriginalVoiceName("黄金微针_260530161724_da15.mp4", "fallback"));
    }

    @Test
    void buildOriginalVoiceName_keepsPlainName() {
        assertEquals("何总原片2原声",
                TrainingAssetNameUtils.buildOriginalVoiceName("何总原片2.mp4", "fallback"));
    }

    @Test
    void toDisplayVoiceName_cleansStoredName() {
        assertEquals("黄金微针_260530161724原声",
                TrainingAssetNameUtils.toDisplayVoiceName("黄金微针_260530161724_da15原声"));
    }

    @Test
    void toDisplayVoiceName_keepsNormalName() {
        assertEquals("何总原声", TrainingAssetNameUtils.toDisplayVoiceName("何总原声"));
    }

    @Test
    void toDisplayTrainingVideoName_stripsOnlyRandomSuffix() {
        assertEquals("黄金微针_260530161724.mp4",
                TrainingAssetNameUtils.toDisplayTrainingVideoName("黄金微针_260530161724_da15.mp4"));
    }

    @Test
    void toDisplayTrainingVideoName_keepsPlainName() {
        assertEquals("何总原片2.mp4",
                TrainingAssetNameUtils.toDisplayTrainingVideoName("何总原片2.mp4"));
    }
}
