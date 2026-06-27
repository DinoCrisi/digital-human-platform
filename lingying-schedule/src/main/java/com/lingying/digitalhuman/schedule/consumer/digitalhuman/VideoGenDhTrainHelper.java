package com.lingying.digitalhuman.schedule.consumer.digitalhuman;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.core.entity.AssetDigitalHuman;
import com.lingying.digitalhuman.core.entity.AssetVoice;
import com.lingying.digitalhuman.core.vo.AssetDigitalHumanVo;
import com.lingying.digitalhuman.integration.digitalhuman.dto.TrainModelCommand;
import com.lingying.digitalhuman.integration.digitalhuman.dto.TrainModelResult;
import com.lingying.digitalhuman.integration.digitalhuman.facade.DigitalHumanIntegrationFacade;
import com.lingying.digitalhuman.schedule.service.IAssetDhVoiceRelationService;
import com.lingying.digitalhuman.schedule.service.IAssetDigitalHumanService;
import com.lingying.digitalhuman.schedule.service.IAssetVoiceService;
import com.lingying.digitalhuman.schedule.util.ScheduleLogUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 视频生数字人：Duix 同步训练（含可选声音克隆）。
 */
@Slf4j
@Component
public class VideoGenDhTrainHelper {

    @Resource
    private IAssetDigitalHumanService digitalHumanService;
    @Resource
    private IAssetVoiceService assetVoiceService;
    @Resource
    private IAssetDhVoiceRelationService dhVoiceRelationService;
    @Resource
    private DigitalHumanIntegrationFacade digitalHumanIntegration;

    public void trainFromExistingVideo(AssetDigitalHumanVo digitalHuman, Long userId) throws IOException {
        if (digitalHuman == null) {
            throw BusinessException.error("数字人不存在");
        }
        String trainingVideoUrl = digitalHuman.getTrainingVideoUrl();
        if (StrUtil.isBlank(trainingVideoUrl)) {
            throw BusinessException.error("训练视频地址为空");
        }
        Long digitalHumanId = digitalHuman.getId();
        String provider = digitalHuman.getDhProviderCode();
        log.info(">>>> 数字人训练开始（视频生） digitalHumanId={}, provider={}, trainingVideoUrl={}",
                digitalHumanId, provider, ScheduleLogUtils.maskUrl(trainingVideoUrl, 200));

        TrainModelCommand command = TrainModelCommand.builder()
                .videoUrl(trainingVideoUrl)
                .modelName(StrUtil.isNotBlank(digitalHuman.getName())
                        ? digitalHuman.getName()
                        : "数字人_" + digitalHumanId)
                .build();

        long startMs = System.currentTimeMillis();
        var response = digitalHumanIntegration.trainModel(digitalHuman.getDhProviderCode(), command);
        long costMs = System.currentTimeMillis() - startMs;
        if (response == null || !response.isSuccess() || response.getData() == null) {
            String errMsg = response != null ? response.getMessage() : "SDK返回为空或数据异常";
            log.warn(">>>> 数字人训练失败（视频生） digitalHumanId={}, provider={}, costMs={}, msg={}",
                    digitalHumanId, provider, costMs, ScheduleLogUtils.truncate(errMsg, 200));
            throw BusinessException.error(errMsg);
        }

        TrainModelResult data = response.getData();
        String modelId = data.getModelId();
        boolean voiceClone = digitalHuman.needCloneVoice();

        boolean updateRes = digitalHumanService.update(new LambdaUpdateWrapper<AssetDigitalHuman>()
                .eq(AssetDigitalHuman::getId, digitalHumanId)
                .eq(AssetDigitalHuman::getStatus, 0)
                .set(AssetDigitalHuman::getThirdpartyId, modelId)
                .set(AssetDigitalHuman::getIsPublic, 0)
                .set(AssetDigitalHuman::getStatus, 1));

        if (!updateRes) {
            throw BusinessException.error("数字人训练成功但数据库状态更新失败");
        }

        if (voiceClone) {
            AssetVoice voice = new AssetVoice();
            voice.setAudioUrl(data.getReferenceAudioUrl());
            if (StrUtil.isNotBlank(data.getLegacyVoiceId())) {
                voice.setThirdpartyId(data.getLegacyVoiceId());
            }
            voice.setName(digitalHuman.getName() + "原声");
            voice.setIsDeleted(0);
            voice.setIsPublic(0);
            voice.setIsTmp(0);
            voice.setUserId(userId);
            voice.setStatus(1);
            assetVoiceService.save(voice);
            dhVoiceRelationService.bindVoice(java.util.List.of(digitalHumanId), voice.getId(), userId);
        }

        log.info(">>>> 数字人训练成功（视频生） digitalHumanId={}, provider={}, costMs={}, modelId={}",
                digitalHumanId, provider, costMs, ScheduleLogUtils.truncate(modelId, 120));
    }
}
