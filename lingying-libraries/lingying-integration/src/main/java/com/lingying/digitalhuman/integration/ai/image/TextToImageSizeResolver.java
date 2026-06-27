package com.lingying.digitalhuman.integration.ai.image;

import com.lingying.digitalhuman.common.enums.ImageAspectRatioEnum;

/**
 * 将通用宽高比解析为厂商可用的 WxH 尺寸字符串。
 */
public final class TextToImageSizeResolver {

    /** 火山 Seedream 5.0+ 总像素下限（1920×1920） */
    public static final long VOLC_MIN_PIXELS = 3_686_400L;

    private TextToImageSizeResolver() {
    }

    public static String resolveSize(String aspectRatio, long minPixels) {
        ImageAspectRatioEnum ratio = ImageAspectRatioEnum.fromCode(aspectRatio);
        return resolveSize(ratio, minPixels);
    }

    public static String resolveSize(ImageAspectRatioEnum ratio, long minPixels) {
        int rw = ratio.getWidthPart();
        int rh = ratio.getHeightPart();
        long height = Math.max(1, Math.round(Math.sqrt((double) minPixels * rh / rw)));
        long width = Math.max(1, Math.round((double) height * rw / rh));
        while (width * height < minPixels) {
            height++;
            width = Math.max(1, Math.round((double) height * rw / rh));
        }
        return width + "x" + height;
    }
}
