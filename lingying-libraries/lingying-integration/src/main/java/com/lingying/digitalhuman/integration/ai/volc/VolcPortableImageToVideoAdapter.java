package com.lingying.digitalhuman.integration.ai.volc;

import com.lingying.digitalhuman.common.enums.AiProviderCodeEnum;
import com.lingying.digitalhuman.integration.ai.spi.AiImageToVideoProvider;
import com.lingying.digitalhuman.integration.volcengine.portable.PortableIntegrationService;
import com.lingying.digitalhuman.integration.ai.dto.VideoGenerationTaskResult;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 火山方舟参考图生视频适配器。
 */
@Component
@RequiredArgsConstructor
@ConditionalOnBean(PortableIntegrationService.class)
public class VolcPortableImageToVideoAdapter implements AiImageToVideoProvider {

    private final PortableIntegrationService portableIntegrationService;

    @Override
    public String providerCode() {
        return AiProviderCodeEnum.VOLC_ARK.getCode();
    }

    @Override
    public String submitRealPersonVideo(String userKey,
                                        String publicImageUrl,
                                        String prompt,
                                        String model,
                                        String ratio,
                                        String resolution,
                                        int durationSeconds,
                                        boolean generateAudio) {
        return portableIntegrationService.submitRealPersonVideo(
                userKey, publicImageUrl, prompt, model, ratio, resolution, durationSeconds, generateAudio);
    }

    @Override
    public String submitRealPersonVideo(String userKey,
                                        List<String> publicImageUrls,
                                        String prompt,
                                        String model,
                                        String ratio,
                                        String resolution,
                                        int durationSeconds,
                                        boolean generateAudio) {
        return portableIntegrationService.submitRealPersonVideo(
                userKey, publicImageUrls, prompt, model, ratio, resolution, durationSeconds, generateAudio);
    }

    @Override
    public VideoGenerationTaskResult getImageToVideoTask(String taskId) {
        return portableIntegrationService.getImageToVideoTask(taskId);
    }

    @Override
    public String pollImageToVideoUntilFinished(String taskId) {
        return portableIntegrationService.pollImageToVideoUntilFinished(taskId);
    }
}
