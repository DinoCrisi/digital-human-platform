package com.lingying.digitalhuman.integration.ai.volc;

import cn.hutool.core.util.StrUtil;
import com.lingying.digitalhuman.common.enums.AiProviderCodeEnum;
import com.lingying.digitalhuman.integration.ai.dto.TextToImageRequest;
import com.lingying.digitalhuman.integration.ai.dto.TextToImageResult;
import com.lingying.digitalhuman.integration.ai.image.TextToImageSizeResolver;
import com.lingying.digitalhuman.integration.ai.spi.AiTextToImageProvider;
import com.lingying.digitalhuman.integration.volcengine.portable.PortableIntegrationService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.stereotype.Component;

/**
 * 火山方舟 HTTP 文生图适配器。
 */
@Component
@RequiredArgsConstructor
@ConditionalOnBean(PortableIntegrationService.class)
public class VolcPortableTextToImageAdapter implements AiTextToImageProvider {

    private final PortableIntegrationService portableIntegrationService;

    @Override
    public String providerCode() {
        return AiProviderCodeEnum.VOLC_ARK.getCode();
    }

    @Override
    public TextToImageResult generateImage(TextToImageRequest request) {
        return portableIntegrationService.generateImage(resolveRequest(request));
    }

    private TextToImageRequest resolveRequest(TextToImageRequest request) {
        if (request == null || StrUtil.isNotBlank(request.getSize())) {
            return request;
        }
        String aspectRatio = request.getAspectRatio();
        if (StrUtil.isBlank(aspectRatio)) {
            return request;
        }
        String size = TextToImageSizeResolver.resolveSize(aspectRatio, TextToImageSizeResolver.VOLC_MIN_PIXELS);
        return request.toBuilder().size(size).build();
    }
}
