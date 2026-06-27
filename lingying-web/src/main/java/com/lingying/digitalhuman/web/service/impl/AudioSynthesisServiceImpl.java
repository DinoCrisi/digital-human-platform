package com.lingying.digitalhuman.web.service.impl;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.common.enums.DigitalHumanProviderCodeEnum;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.core.dto.AudioSynthesisFastDto;
import com.lingying.digitalhuman.core.entity.AudioSynthesis;
import com.lingying.digitalhuman.core.mq.MqProducer;
import com.lingying.digitalhuman.core.mq.msg.AudioSynthesisTaskPayload;
import com.lingying.digitalhuman.web.mapper.AudioSynthesisMapper;
import com.lingying.digitalhuman.web.service.IAudioSynthesisService;
import com.lingying.digitalhuman.web.utils.SecurityUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Slf4j
@Service
public class AudioSynthesisServiceImpl extends ServiceImpl<AudioSynthesisMapper, AudioSynthesis> implements IAudioSynthesisService {

    @Resource
    private MqProducer mqProducer;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long submitSynthesisTask(AudioSynthesisFastDto info) {
        if (StrUtil.isBlank(info.getTextContent())) {
            throw BusinessException.error("口播文案不能为空");
        }
        Long userId = SecurityUtils.getUserId();

        // 1. 数据落库，状态设为"0-合成中"
        AudioSynthesis synthesis = new AudioSynthesis();
        synthesis.setUserId(userId);
        synthesis.setSourceAudioUrl(info.getSourceAudioUrl());
        synthesis.setTextContent(info.getTextContent());
        synthesis.setStatus(0); // 0-合成中
        synthesis.setDhProviderCode(DigitalHumanProviderCodeEnum.defaultProvider().getCode());
        synthesis.setCostPoints(1); // 默认扣除1点，具体视业务定
        this.save(synthesis);

        AudioSynthesisTaskPayload payload = new AudioSynthesisTaskPayload();
        payload.setUserId(userId);
        payload.setSynthesisId(synthesis.getId());
        payload.setSseId(SecurityUtils.getSseId());

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                mqProducer.send(MqTopicConstants.AUDIO_SYNTHESIS_TASK, JSON.toJSONString(payload));
            }
        });
        return synthesis.getId();
    }
}