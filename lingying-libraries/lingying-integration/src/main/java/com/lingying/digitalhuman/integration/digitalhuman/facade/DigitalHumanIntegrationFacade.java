package com.lingying.digitalhuman.integration.digitalhuman.facade;

import com.lingying.digitalhuman.integration.digitalhuman.config.DigitalHumanProviderRegistry;
import com.lingying.digitalhuman.integration.digitalhuman.dto.*;
import com.lingying.digitalhuman.integration.digitalhuman.spi.DigitalHumanProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.io.IOException;

/**
 * 数字人域统一门面，业务层唯一推荐入口。
 * <p>
 * 带 {@code dhProviderCode} 的重载用于 MQ/定时任务按库表路由；
 * 无参重载使用 {@code integration.digital-human.provider} 默认值。
 */
@Service
@RequiredArgsConstructor
public class DigitalHumanIntegrationFacade {

    private final DigitalHumanProviderRegistry providerRegistry;

    /**
     * 训练数字人模型。
     *
     * @param dhProviderCode 库表 dh_provider_code，null 时用 yml 默认
     */
    public IntegrationResult<TrainModelResult> trainModel(String dhProviderCode, TrainModelCommand command)
            throws IOException {
        return provider(dhProviderCode).trainModel(command);
    }

    /** 使用默认数字人厂商训练模型。 */
    public IntegrationResult<TrainModelResult> trainModel(TrainModelCommand command) throws IOException {
        return trainModel(null, command);
    }

    /**
     * 提交口播视频生成任务。
     *
     * @param dhProviderCode 库表 dh_provider_code
     */
    public IntegrationResult<SubmitTaskResult> generateVideo(String dhProviderCode, GenerateVideoCommand command)
            throws IOException {
        return provider(dhProviderCode).generateVideo(command);
    }

    /** 使用默认厂商提交口播视频任务。 */
    public IntegrationResult<SubmitTaskResult> generateVideo(GenerateVideoCommand command) throws IOException {
        return generateVideo(null, command);
    }

    /**
     * 提交快速口播视频任务（已有音频 URL）。
     */
    public IntegrationResult<SubmitTaskResult> fastGenerateVideo(String dhProviderCode, FastGenerateVideoCommand command)
            throws IOException {
        return provider(dhProviderCode).fastGenerateVideo(command);
    }

    public IntegrationResult<SubmitTaskResult> fastGenerateVideo(FastGenerateVideoCommand command) throws IOException {
        return fastGenerateVideo(null, command);
    }

    /**
     * 提交 TTS / 口播音频生成任务。
     */
    public IntegrationResult<SubmitTaskResult> generateAudio(String dhProviderCode, GenerateAudioCommand command)
            throws IOException {
        return provider(dhProviderCode).generateAudio(command);
    }

    public IntegrationResult<SubmitTaskResult> generateAudio(GenerateAudioCommand command) throws IOException {
        return generateAudio(null, command);
    }

    /**
     * 查询异步任务状态。
     */
    public IntegrationResult<TaskStatusResult> getTaskStatus(String dhProviderCode, String taskCode)
            throws IOException {
        return provider(dhProviderCode).getTaskStatus(taskCode);
    }

    /**
     * 查询成片视频信息。
     */
    public IntegrationResult<VideoInfoResult> getVideoInfo(String dhProviderCode, String videoId) throws IOException {
        return provider(dhProviderCode).getVideoInfo(videoId);
    }

    /**
     * 解析实际使用的厂商编码（调试用或落库校验）。
     */
    public String activeProviderCode(String dhProviderCode) {
        return provider(dhProviderCode).providerCode();
    }

    private DigitalHumanProvider provider(String dhProviderCode) {
        return providerRegistry.getProvider(dhProviderCode);
    }
}
