package com.lingying.digitalhuman.integration.digitalhuman.spi;

import com.lingying.digitalhuman.integration.digitalhuman.dto.*;

import java.io.IOException;

/**
 * 数字人能力 SPI（厂商无关契约）。
 * <p>
 * 实现类通过 Spring 注册到 {@link com.lingying.digitalhuman.integration.digitalhuman.config.DigitalHumanProviderRegistry}。
 */
public interface DigitalHumanProvider {

    /**
     * 厂商编码，与库表 {@code dh_provider_code} 一致（如 {@code duix}）。
     */
    String providerCode();

    /**
     * 训练数字人模型（上传训练视频等）。
     */
    IntegrationResult<TrainModelResult> trainModel(TrainModelCommand command) throws IOException;

    /**
     * 文案 + 参考音频生成口播视频（异步）。
     */
    IntegrationResult<SubmitTaskResult> generateVideo(GenerateVideoCommand command) throws IOException;

    /**
     * 使用已有音频 URL 快速生成口播视频（异步）。
     */
    IntegrationResult<SubmitTaskResult> fastGenerateVideo(FastGenerateVideoCommand command) throws IOException;

    /**
     * 根据参考音频与文案生成 TTS 音频（异步）。
     */
    IntegrationResult<SubmitTaskResult> generateAudio(GenerateAudioCommand command) throws IOException;

    /**
     * 按任务编码查询异步任务状态。
     *
     * @param taskCode 提交任务时返回的 taskCode
     */
    IntegrationResult<TaskStatusResult> getTaskStatus(String taskCode) throws IOException;

    /**
     * 查询成片视频元信息。
     *
     * @param videoId 第三方视频 ID（如 Duix video_id）
     */
    IntegrationResult<VideoInfoResult> getVideoInfo(String videoId) throws IOException;
}
