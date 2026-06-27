package com.lingying.digitalhuman.integration.volcengine.support;

import com.lingying.digitalhuman.common.enums.AssetImgTaskTypeEnum;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.common.util.AssetImgTaskTypeResolver;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AssetImgTaskTypeResolverTest {

    @Test
    void resolve_shouldPreferDbTaskType() {
        AssetImgTaskTypeEnum type = AssetImgTaskTypeResolver.resolve(
                AssetImgTaskTypeEnum.IMG_OPTIMIZE.getCode(),
                AssetImgTaskTypeEnum.IMG_OPTIMIZE.getCode());
        assertEquals(AssetImgTaskTypeEnum.IMG_OPTIMIZE, type);
    }

    @Test
    void resolve_shouldRejectPayloadMismatch() {
        assertThrows(BusinessException.class, () -> AssetImgTaskTypeResolver.resolve(
                AssetImgTaskTypeEnum.TEXT_GEN.getCode(),
                AssetImgTaskTypeEnum.IMG_OPTIMIZE.getCode()));
    }

    @Test
    void resolve_shouldFallbackToPayloadForLegacyRows() {
        AssetImgTaskTypeEnum type = AssetImgTaskTypeResolver.resolve(
                null, AssetImgTaskTypeEnum.IMG_OPTIMIZE.getCode());
        assertEquals(AssetImgTaskTypeEnum.IMG_OPTIMIZE, type);
    }
}
