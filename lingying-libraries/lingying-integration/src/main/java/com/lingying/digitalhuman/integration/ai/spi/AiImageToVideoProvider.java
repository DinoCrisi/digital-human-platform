package com.lingying.digitalhuman.integration.ai.spi;

import com.lingying.digitalhuman.integration.ai.dto.VideoGenerationTaskResult;

import java.util.List;

/**
 * 参考图生视频能力 SPI（火山 Seedance 真人视频等）。
 */
public interface AiImageToVideoProvider {

    /** 厂商编码（如 volc-ark）。 */
    String providerCode();

    /**
     * 提交图生视频任务。
     *
     * @return 第三方异步任务 ID
     */
    String submitRealPersonVideo(String userKey,
                                 String publicImageUrl,
                                 String prompt,
                                 String model,
                                 String ratio,
                                 String resolution,
                                 int durationSeconds,
                                 boolean generateAudio);

    String submitRealPersonVideo(String userKey,
                                 List<String> publicImageUrls,
                                 String prompt,
                                 String model,
                                 String ratio,
                                 String resolution,
                                 int durationSeconds,
                                 boolean generateAudio);

    /**
     * 查询图生视频任务状态（单次）。
     */
    VideoGenerationTaskResult getImageToVideoTask(String taskId);

    /**
     * 轮询直至成功，返回成片 URL。
     */
    String pollImageToVideoUntilFinished(String taskId);

    /**
     * 提交并轮询至完成，返回成片 URL。
     */
    default String generateRealPersonVideo(String userKey,
                                         String publicImageUrl,
                                         String prompt,
                                         String model,
                                         String ratio,
                                         String resolution,
                                         int durationSeconds,
                                         boolean generateAudio) {
        String taskId = submitRealPersonVideo(userKey, publicImageUrl, prompt, model, ratio, resolution,
                durationSeconds, generateAudio);
        return pollImageToVideoUntilFinished(taskId);
    }

    default String generateRealPersonVideo(String userKey,
                                         List<String> publicImageUrls,
                                         String prompt,
                                         String model,
                                         String ratio,
                                         String resolution,
                                         int durationSeconds,
                                         boolean generateAudio) {
        String taskId = submitRealPersonVideo(userKey, publicImageUrls, prompt, model, ratio, resolution,
                durationSeconds, generateAudio);
        return pollImageToVideoUntilFinished(taskId);
    }
}
