package com.lingying.digitalhuman.integration.ai.spi;

import com.lingying.digitalhuman.integration.ai.dto.TextToImageRequest;
import com.lingying.digitalhuman.integration.ai.dto.TextToImageResult;

/**
 * 文生图能力 SPI。
 */
public interface AiTextToImageProvider {

    /** 厂商编码（如 volc-ark）。 */
    String providerCode();

    /**
     * 根据提示词生成图片。
     *
     * @param request 含 model、prompt、size 等参数
     */
    TextToImageResult generateImage(TextToImageRequest request);
}
