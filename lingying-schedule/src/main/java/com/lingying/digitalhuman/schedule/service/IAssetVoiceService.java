package com.lingying.digitalhuman.schedule.service;

import com.lingying.digitalhuman.core.entity.AssetVoice;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * <p>
 * 音色库表 服务类
 * </p>
 *
 * @author codegen
 * @since 2026-05-07
 */
public interface IAssetVoiceService extends IService<AssetVoice> {

    AssetVoice queryById(Long effectiveVoiceId);

    AssetVoice queryByIdAny(Long voiceId);
}
