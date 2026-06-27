package com.lingying.digitalhuman.schedule.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.lingying.digitalhuman.core.entity.AssetTrainingVideo;
import com.lingying.digitalhuman.core.mq.MqMessage;

/**
 * <p>
 * 训练视频素材库表 服务类
 * </p>
 *
 * @author codegen
 * @since 2026-04-30
 */
public interface IAssetTrainingVideoService extends IService<AssetTrainingVideo> {

    /**
     * 根据ID查询视频
     * @param: id 训练视频ID
     * @since: 2026/4/30
     */
    AssetTrainingVideo queryById(Long id);

    /**
     * 按 ID 查询，忽略逻辑删除（续跑、重试专用）。
     */
    AssetTrainingVideo queryByIdAny(Long id);
}
