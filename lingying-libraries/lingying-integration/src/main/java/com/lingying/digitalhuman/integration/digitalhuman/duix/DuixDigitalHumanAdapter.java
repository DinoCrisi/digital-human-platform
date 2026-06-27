package com.lingying.digitalhuman.integration.digitalhuman.duix;

import com.lingying.digitalhuman.common.enums.DigitalHumanProviderCodeEnum;
import com.lingying.digitalhuman.integration.digitalhuman.dto.*;
import com.lingying.digitalhuman.integration.digitalhuman.spi.DigitalHumanProvider;
import com.lingying.digitalhuman.integration.duix.DuixAvatarSdk;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;

/**
 * Duix 数字人 API 适配器。由 {@link com.lingying.digitalhuman.integration.duix.DuixConfig} 注册为 Bean。
 */
@Slf4j
@RequiredArgsConstructor
public class DuixDigitalHumanAdapter implements DigitalHumanProvider {

    private final DuixAvatarSdk duixAvatarSdk;

    @Override
    public String providerCode() {
        return DigitalHumanProviderCodeEnum.DUIX.getCode();
    }

    @Override
    public IntegrationResult<TrainModelResult> trainModel(TrainModelCommand command) throws IOException {
        return DuixDtoMapper.fromDuixTrainModel(duixAvatarSdk.trainModel(DuixDtoMapper.toDuix(command)));
    }

    @Override
    public IntegrationResult<SubmitTaskResult> generateVideo(GenerateVideoCommand command) throws IOException {
        return DuixDtoMapper.fromDuixVideo(duixAvatarSdk.generateVideo(DuixDtoMapper.toDuix(command)));
    }

    @Override
    public IntegrationResult<SubmitTaskResult> fastGenerateVideo(FastGenerateVideoCommand command) throws IOException {
        return DuixDtoMapper.fromDuixVideo(duixAvatarSdk.fastGenerateVideo(DuixDtoMapper.toDuix(command)));
    }

    @Override
    public IntegrationResult<SubmitTaskResult> generateAudio(GenerateAudioCommand command) throws IOException {
        return DuixDtoMapper.fromDuixAudio(duixAvatarSdk.generateAudio(DuixDtoMapper.toDuix(command)));
    }

    @Override
    public IntegrationResult<TaskStatusResult> getTaskStatus(String taskCode) throws IOException {
        log.info("[Duix适配] getTaskStatus 请求参数 taskCode={}", taskCode);
        IntegrationResult<TaskStatusResult> mapped =
                DuixDtoMapper.fromDuixTaskStatus(duixAvatarSdk.getTaskStatus(taskCode));
        log.info("[Duix适配] getTaskStatus 映射结果 taskCode={} {}", taskCode, formatTaskStatusResult(mapped));
        return mapped;
    }

    @Override
    public IntegrationResult<VideoInfoResult> getVideoInfo(String videoId) throws IOException {
        log.info("[Duix适配] getVideoInfo 请求参数 videoId={}", videoId);
        IntegrationResult<VideoInfoResult> mapped =
                DuixDtoMapper.fromDuixVideoInfo(duixAvatarSdk.getVideoInfo(videoId));
        log.info("[Duix适配] getVideoInfo 映射结果 videoId={} {}", videoId, formatVideoInfoResult(mapped));
        return mapped;
    }

    private static String formatTaskStatusResult(IntegrationResult<TaskStatusResult> result) {
        if (result == null) {
            return "result=null";
        }
        TaskStatusResult data = result.getData();
        if (data == null) {
            return String.format("code=%d, envelopeMsg=%s, data=null",
                    result.getCode(), result.getMessage());
        }
        return String.format("code=%d, envelopeMsg=%s, status=%s, progress=%s, taskMsg=%s",
                result.getCode(), result.getMessage(), data.getStatus(), data.getProgress(), data.getMessage());
    }

    private static String formatVideoInfoResult(IntegrationResult<VideoInfoResult> result) {
        if (result == null) {
            return "result=null";
        }
        VideoInfoResult data = result.getData();
        if (data == null) {
            return String.format("code=%d, envelopeMsg=%s, data=null",
                    result.getCode(), result.getMessage());
        }
        String videoUrl = data.getVideoUrl();
        String maskedUrl = videoUrl == null ? null
                : (videoUrl.length() <= 120 ? videoUrl : videoUrl.substring(0, 80) + "...(masked)");
        return String.format("code=%d, envelopeMsg=%s, videoUrl=%s, duration=%s, resolution=%s",
                result.getCode(), result.getMessage(), maskedUrl, data.getDuration(), data.getResolution());
    }
}
