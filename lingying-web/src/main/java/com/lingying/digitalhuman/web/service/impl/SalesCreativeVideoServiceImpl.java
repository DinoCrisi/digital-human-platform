package com.lingying.digitalhuman.web.service.impl;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.lingying.digitalhuman.common.constant.VideoProjectCreateType;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.common.enums.DigitalHumanProviderCodeEnum;
import com.lingying.digitalhuman.common.enums.PromptDictTypeEnum;
import com.lingying.digitalhuman.common.enums.TmpFeatureCodeEnum;
import com.lingying.digitalhuman.common.enums.VideoProjectStatus;
import com.lingying.digitalhuman.taskqueue.TaskQueueService;
import com.lingying.digitalhuman.taskqueue.TaskQueueTypes;
import com.lingying.digitalhuman.core.dto.ImgGenDHDto;
import com.lingying.digitalhuman.core.dto.SalesCreativeVideoSubmitDto;
import com.lingying.digitalhuman.core.entity.AssetDigitalHuman;
import com.lingying.digitalhuman.core.entity.AssetVoice;
import com.lingying.digitalhuman.core.entity.VideoProject;
import com.lingying.digitalhuman.core.mq.MqProducer;
import com.lingying.digitalhuman.core.mq.msg.SalesCreativeVideoTaskPayload;
import com.lingying.digitalhuman.core.salescreative.SalesCreativeConstants;
import com.lingying.digitalhuman.core.salescreative.SalesCreativePipelineCodec;
import com.lingying.digitalhuman.core.salescreative.SalesCreativePipelineContext;
import com.lingying.digitalhuman.web.service.IAssetDigitalHumanService;
import com.lingying.digitalhuman.web.service.IAssetVoiceService;
import com.lingying.digitalhuman.web.service.IPromptDictService;
import com.lingying.digitalhuman.web.service.ISalesCreativeVideoService;
import com.lingying.digitalhuman.web.service.IVideoProjectService;
import com.lingying.digitalhuman.web.utils.SecurityUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.util.Objects;

@Slf4j
@Service
public class SalesCreativeVideoServiceImpl implements ISalesCreativeVideoService {

    @Resource
    private IVideoProjectService videoProjectService;
    @Resource
    private IAssetDigitalHumanService digitalHumanService;
    @Resource
    private IAssetVoiceService assetVoiceService;
    @Resource
    private IPromptDictService promptDictService;
    @Resource
    private MqProducer mqProducer;
    @Resource
    private TaskQueueService taskQueueService;

    @Transactional(rollbackFor = Exception.class)
    @Override
    public String submit(SalesCreativeVideoSubmitDto dto) {
        Long userId = SecurityUtils.getUserId();
        String sseId = SecurityUtils.getSseId();
        String emotionalPrompt = promptDictService.requirePromptValue(
                dto.getVoiceToneId(), PromptDictTypeEnum.VOICE_TONE);

        AssetVoice voice = assetVoiceService.checkVoice(dto.getVoiceId());
        ImgGenDHDto dhDto = dto.getDigitalHuman();
        Long digitalHumanId = digitalHumanService.prepareImgGenDigitalHumanForSales(dhDto);
        AssetDigitalHuman digitalHuman = digitalHumanService.getById(digitalHumanId);

        VideoProject project = new VideoProject();
        project.setUserId(userId);
        project.setTitle(dto.getTitle().trim());
        project.setScriptText(dto.getScriptText().trim());
        project.setDigitalHumanId(digitalHumanId);
        project.setVoiceId(dto.getVoiceId());
        project.setEmotionalTone(emotionalPrompt);
        project.setVoiceTone(emotionalPrompt);
        project.setVoiceSpeed(normalizeVoiceSpeed(dto.getVoiceSpeed()));
        project.setResultAudioUrl(voice.getAudioUrl());
        project.setThirdpartyDhId(digitalHuman.getThirdpartyId());
        project.setDhProviderCode(resolveDhProviderCode(digitalHuman.getDhProviderCode()));
        project.setCreateType(VideoProjectCreateType.SALES_CREATIVE);
        project.setStatus(VideoProjectStatus.QUEUED.getCode());
        project.setGeneratorTotalTime(SalesCreativeConstants.DEFAULT_GENERATOR_TOTAL_SECONDS);

        SalesCreativePipelineContext ctx = new SalesCreativePipelineContext();
        ctx.setSseId(sseId);
        ctx.setDigitalHumanId(digitalHumanId);
        ctx.setTimelineFps(dto.getTimelineFps() != null && dto.getTimelineFps() > 0 ? dto.getTimelineFps() : 30);
        ctx.setStage(SalesCreativePipelineContext.STAGE_INIT);
        project.setPipelineContext(SalesCreativePipelineCodec.toJson(ctx));

        videoProjectService.save(project);
        Long projectId = project.getId();

        taskQueueService.preDeductAndRecord(userId, TaskQueueTypes.COMPOSE_VIDEO, projectId, 1,
                TmpFeatureCodeEnum.COMPOSE_VIDEO_CODE);

        SalesCreativeVideoTaskPayload payload = new SalesCreativeVideoTaskPayload();
        payload.setProjectId(projectId);
        payload.setUserId(userId);
        payload.setSseId(sseId);

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    mqProducer.send(MqTopicConstants.SALES_CREATIVE_VIDEO_TASK, JSON.toJSONString(payload));
                    log.info(">>>> 销售创作一体化任务已投递 MQ, projectId={}", projectId);
                } catch (Exception ex) {
                    log.error(">>>> 销售创作事务已提交但 MQ 投递失败, projectId={}", projectId, ex);
                }
            }
        });

        digitalHumanService.addUse(digitalHumanId, userId);
        return String.valueOf(projectId);
    }

    private static BigDecimal normalizeVoiceSpeed(BigDecimal voiceSpeed) {
        if (voiceSpeed == null) {
            return BigDecimal.ONE;
        }
        if (voiceSpeed.compareTo(new BigDecimal("0.5")) < 0
                || voiceSpeed.compareTo(new BigDecimal("2")) > 0) {
            return BigDecimal.ONE;
        }
        return voiceSpeed.stripTrailingZeros();
    }

    private static String resolveDhProviderCode(String code) {
        if (StrUtil.isNotBlank(code)) {
            return DigitalHumanProviderCodeEnum.fromCode(code).getCode();
        }
        return DigitalHumanProviderCodeEnum.defaultProvider().getCode();
    }
}
