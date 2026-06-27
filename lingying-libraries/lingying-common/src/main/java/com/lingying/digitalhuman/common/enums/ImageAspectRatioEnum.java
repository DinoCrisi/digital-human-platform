package com.lingying.digitalhuman.common.enums;

import cn.hutool.core.util.StrUtil;
import com.lingying.digitalhuman.common.exception.BusinessException;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 文生图宽高比（厂商无关，与图生视频 ratio 约定一致）。
 */
@Getter
@RequiredArgsConstructor
public enum ImageAspectRatioEnum {

    SQUARE("1:1", 1, 1),
    LANDSCAPE_16_9("16:9", 16, 9),
    PORTRAIT_9_16("9:16", 9, 16),
    LANDSCAPE_4_3("4:3", 4, 3),
    PORTRAIT_3_4("3:4", 3, 4);

    private final String code;
    private final int widthPart;
    private final int heightPart;

    public static ImageAspectRatioEnum fromCode(String code) {
        if (StrUtil.isBlank(code)) {
            return defaultRatio();
        }
        String normalized = code.trim();
        for (ImageAspectRatioEnum value : values()) {
            if (value.code.equals(normalized)) {
                return value;
            }
        }
        throw BusinessException.error("不支持的图片比例: " + code);
    }

    public static ImageAspectRatioEnum defaultRatio() {
        return SQUARE;
    }
}
