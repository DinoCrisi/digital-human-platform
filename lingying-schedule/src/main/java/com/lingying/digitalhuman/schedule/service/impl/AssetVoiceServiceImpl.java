package com.lingying.digitalhuman.schedule.service.impl;

import com.lingying.digitalhuman.core.entity.AssetVoice;
import com.lingying.digitalhuman.schedule.mapper.AssetVoiceMapper;
import com.lingying.digitalhuman.schedule.service.IAssetVoiceService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * <p>
 * 音色库表 服务实现类
 * </p>
 *
 * @author codegen
 * @since 2026-05-07
 */
@Service
public class AssetVoiceServiceImpl extends ServiceImpl<AssetVoiceMapper, AssetVoice> implements IAssetVoiceService {

    @Override
    public AssetVoice queryById(Long effectiveVoiceId) {
        return baseMapper.queryById(effectiveVoiceId);
    }

    @Override
    public AssetVoice queryByIdAny(Long voiceId) {
        if (voiceId == null) {
            return null;
        }
        return baseMapper.selectByIdAny(voiceId);
    }
}
