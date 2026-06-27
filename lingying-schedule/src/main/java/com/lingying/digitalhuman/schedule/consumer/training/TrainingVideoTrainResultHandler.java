package com.lingying.digitalhuman.schedule.consumer.training;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.core.entity.AssetTrainingVideo;
import com.lingying.digitalhuman.core.entity.AssetVoice;
import com.lingying.digitalhuman.core.util.TrainingAssetNameUtils;
import com.lingying.digitalhuman.integration.digitalhuman.dto.TrainModelResult;
import com.lingying.digitalhuman.schedule.service.IAssetTrainingVideoService;
import com.lingying.digitalhuman.schedule.service.IAssetVoiceService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 训练视频第三方训练成功后的落库。口播合成以 {@code audio_url} 为准，第三方音色 ID 仅作遗留字段。
 */
@Slf4j
@Component
public class TrainingVideoTrainResultHandler {

    @Resource
    IAssetVoiceService assetVoiceService;
    @Resource
    IAssetTrainingVideoService assetTrainingVideoService;

    static DateTimeFormatter dtf = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss_SSSS");

    @Transactional(rollbackFor = Exception.class)
    public boolean persistTrainSuccess(AssetTrainingVideo video, TrainModelResult data) {
        validateResult(video, data);

        String duixModelId = data.getModelId().trim();
        String referenceAudioUrl = data.getReferenceAudioUrl().trim();
        String legacyVoiceId = StrUtil.trimToNull(data.getLegacyVoiceId());

        Long localVoiceId = saveOrUpdateLocalVoice(video, legacyVoiceId, referenceAudioUrl);
        boolean updated = bindTrainingVideo(video.getId(), localVoiceId, duixModelId);

        if (updated) {
            log.info(">>>> 训练视频 {} 训练落库完成: localVoiceId={}, duixModelId={}, audioUrl={}",
                    video.getId(), localVoiceId, duixModelId, referenceAudioUrl);
        }
        return updated;
    }

    private void validateResult(AssetTrainingVideo video, TrainModelResult data) {
        if (video == null || video.getId() == null) {
            throw BusinessException.error("训练视频不存在");
        }
        if (data == null || StrUtil.isBlank(data.getModelId())) {
            throw BusinessException.error("第三方未返回数字人模型ID");
        }
        if (StrUtil.isBlank(data.getReferenceAudioUrl())) {
            throw BusinessException.error("第三方未返回参考音频地址");
        }
    }

    private Long saveOrUpdateLocalVoice(AssetTrainingVideo video, String legacyVoiceId, String audioUrl) {
        String voiceName = TrainingAssetNameUtils.buildOriginalVoiceName(
                video.getName(), LocalDateTime.now().format(dtf));
        Long existingLocalVoiceId = video.getVoiceId();

        if (existingLocalVoiceId != null) {
            LambdaUpdateWrapper<AssetVoice> uw = new LambdaUpdateWrapper<AssetVoice>()
                    .eq(AssetVoice::getId, existingLocalVoiceId)
                    .eq(AssetVoice::getUserId, video.getUserId())
                    .set(AssetVoice::getName, voiceName)
                    .set(AssetVoice::getAudioUrl, audioUrl)
                    .set(AssetVoice::getStatus, 1)
                    .set(AssetVoice::getIsTmp, video.getIsTmp())
                    .set(AssetVoice::getErrorMsg, null);
            if (StrUtil.isNotBlank(legacyVoiceId)) {
                uw.set(AssetVoice::getThirdpartyId, legacyVoiceId);
            }
            if (assetVoiceService.update(uw)) {
                return existingLocalVoiceId;
            }
            log.warn(">>>> 训练视频 {} 原绑定音色 {} 更新失败，将新建音色记录", video.getId(), existingLocalVoiceId);
        }

        AssetVoice voice = new AssetVoice();
        voice.setUserId(video.getUserId());
        voice.setName(voiceName);
        voice.setAudioUrl(audioUrl);
        if (StrUtil.isNotBlank(legacyVoiceId)) {
            voice.setThirdpartyId(legacyVoiceId);
        }
        voice.setStatus(1);
        voice.setIsPublic(0);
        voice.setIsTmp(video.getIsTmp() == null ? 0 : video.getIsTmp());
        voice.setIsDeleted(0);
        assetVoiceService.save(voice);

        Long localVoiceId = voice.getId();
        if (localVoiceId == null) {
            throw BusinessException.error("保存音色失败，未生成音色主键");
        }
        return localVoiceId;
    }

    private boolean bindTrainingVideo(Long trainingVideoId, Long localVoiceId, String duixModelId) {
        return assetTrainingVideoService.update(new LambdaUpdateWrapper<AssetTrainingVideo>()
                .eq(AssetTrainingVideo::getId, trainingVideoId)
                .in(AssetTrainingVideo::getTrainingStatus, List.of(0, 2))
                .set(AssetTrainingVideo::getTrainingStatus, 1)
                .set(AssetTrainingVideo::getThirdpartyId, duixModelId)
                .set(AssetTrainingVideo::getVoiceId, localVoiceId));
    }
}
