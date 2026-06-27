package com.lingying.digitalhuman.schedule.service.impl;

import com.lingying.digitalhuman.core.entity.AssetTrainingVideo;
import com.lingying.digitalhuman.schedule.mapper.AssetTrainingVideoMapper;
import com.lingying.digitalhuman.schedule.service.IAssetTrainingVideoService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * <p>
 * 训练视频素材库表 服务实现类
 * </p>
 *
 * @author codegen
 * @since 2026-04-30
 */
@Service
public class AssetTrainingVideoServiceImpl extends ServiceImpl<AssetTrainingVideoMapper, AssetTrainingVideo> implements IAssetTrainingVideoService {

    @Override
    public AssetTrainingVideo queryById(Long id) {
        return this.getById(id);
    }

    @Override
    public AssetTrainingVideo queryByIdAny(Long id) {
        if (id == null) {
            return null;
        }
        return baseMapper.selectByIdAny(id);
    }

}
