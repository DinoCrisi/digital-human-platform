package com.lingying.digitalhuman.integration.ai.facade;

import com.lingying.digitalhuman.integration.ai.config.AiProviderRegistry;
import com.lingying.digitalhuman.integration.ai.spi.AiImageToVideoProvider;
import com.lingying.digitalhuman.integration.ai.dto.TextToImageRequest;
import com.lingying.digitalhuman.integration.ai.dto.TextToImageResult;
import com.lingying.digitalhuman.integration.ai.dto.VideoGenerationTaskResult;
import io.reactivex.Flowable;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * AI 生成域统一门面（流式对话、文生图、真人图生视频）。
 * <p>
 * 带 {@code aiProviderCode} 的重载用于按库表 {@code ai_provider_code} 路由。
 */
@Service
@RequiredArgsConstructor
public class AiIntegrationFacade {

    private final AiProviderRegistry providerRegistry;

    public Flowable<String> streamChatReactive(String aiProviderCode,
                                                 String model,
                                                 String systemPrompt,
                                                 String userPrompt,
                                                 String logLabel) {
        return providerRegistry.getChatProvider(aiProviderCode)
                .streamChatReactive(model, systemPrompt, userPrompt, logLabel);
    }

    public Flowable<String> streamChatReactive(String model, String systemPrompt, String userPrompt, String logLabel) {
        return streamChatReactive(null, model, systemPrompt, userPrompt, logLabel);
    }

    public TextToImageResult generateImage(String aiProviderCode, TextToImageRequest request) {
        return providerRegistry.getTextToImageProvider(aiProviderCode).generateImage(request);
    }

    public TextToImageResult generateImage(TextToImageRequest request) {
        return generateImage(null, request);
    }

    public String submitRealPersonVideo(String aiProviderCode,
                                        String userKey,
                                        String publicImageUrl,
                                        String prompt,
                                        String model,
                                        String ratio,
                                        String resolution,
                                        int durationSeconds,
                                        boolean generateAudio) {
        return imageToVideo(aiProviderCode).submitRealPersonVideo(userKey, publicImageUrl, prompt, model, ratio,
                resolution, durationSeconds, generateAudio);
    }

    public String submitRealPersonVideo(String aiProviderCode,
                                        String userKey,
                                        List<String> publicImageUrls,
                                        String prompt,
                                        String model,
                                        String ratio,
                                        String resolution,
                                        int durationSeconds,
                                        boolean generateAudio) {
        return imageToVideo(aiProviderCode).submitRealPersonVideo(userKey, publicImageUrls, prompt, model, ratio,
                resolution, durationSeconds, generateAudio);
    }

    public VideoGenerationTaskResult getImageToVideoTask(String aiProviderCode, String taskId) {
        return imageToVideo(aiProviderCode).getImageToVideoTask(taskId);
    }

    public String pollImageToVideoUntilFinished(String aiProviderCode, String taskId) {
        return imageToVideo(aiProviderCode).pollImageToVideoUntilFinished(taskId);
    }

    /**
     * 提交并轮询至完成，返回成片 URL。
     */
    public String generateRealPersonVideo(String aiProviderCode,
                                          String userKey,
                                          String publicImageUrl,
                                          String prompt,
                                          String model,
                                          String ratio,
                                          String resolution,
                                          int durationSeconds,
                                          boolean generateAudio) {
        return imageToVideo(aiProviderCode).generateRealPersonVideo(userKey, publicImageUrl, prompt, model, ratio,
                resolution, durationSeconds, generateAudio);
    }

    public String generateRealPersonVideo(String userKey,
                                          String publicImageUrl,
                                          String prompt,
                                          String model,
                                          String ratio,
                                          String resolution,
                                          int durationSeconds,
                                          boolean generateAudio) {
        return generateRealPersonVideo(null, userKey, publicImageUrl, prompt, model, ratio, resolution,
                durationSeconds, generateAudio);
    }

    public String generateRealPersonVideo(String aiProviderCode,
                                          String userKey,
                                          List<String> publicImageUrls,
                                          String prompt,
                                          String model,
                                          String ratio,
                                          String resolution,
                                          int durationSeconds,
                                          boolean generateAudio) {
        return imageToVideo(aiProviderCode).generateRealPersonVideo(userKey, publicImageUrls, prompt, model, ratio,
                resolution, durationSeconds, generateAudio);
    }

    public String generateRealPersonVideo(String userKey,
                                          List<String> publicImageUrls,
                                          String prompt,
                                          String model,
                                          String ratio,
                                          String resolution,
                                          int durationSeconds,
                                          boolean generateAudio) {
        return generateRealPersonVideo(null, userKey, publicImageUrls, prompt, model, ratio, resolution,
                durationSeconds, generateAudio);
    }

    public boolean isChatAvailable() {
        return providerRegistry.isChatAvailable();
    }

    public String activeProviderCode(String aiProviderCode) {
        return providerRegistry.getChatProvider(aiProviderCode).providerCode();
    }

    private AiImageToVideoProvider imageToVideo(String aiProviderCode) {
        return providerRegistry.getImageToVideoProvider(aiProviderCode);
    }
}
