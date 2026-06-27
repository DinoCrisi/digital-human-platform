package com.lingying.digitalhuman.schedule.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.lingying.digitalhuman.core.entity.AssetDhVoiceRelation;

import java.util.List;

/**
 * <p>
 * 数字人与音色绑定关系表 服务类
 * </p>
 *
 * @author codegen
 * @since 2026-05-15
 */
public interface IAssetDhVoiceRelationService extends IService<AssetDhVoiceRelation> {
    /**
     * 解绑音色
     * @param:
     * @since: 2026/5/15
     */
    void unbindVoice(List<Long> digitalHumanIds, Long voiceId, Long userId);

    /**
     * 绑定音色
     * @param: dhIdList 本次要绑定的数字人ID列表
     * @since: 2026/5/15
     */
    void bindVoice(List<Long> dhIdList, Long voiceId, Long userId);
}
