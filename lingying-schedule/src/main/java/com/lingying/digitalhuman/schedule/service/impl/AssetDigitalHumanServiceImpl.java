package com.lingying.digitalhuman.schedule.service.impl;

import com.lingying.digitalhuman.core.entity.AssetDigitalHuman;
import com.lingying.digitalhuman.core.vo.AssetDigitalHumanVo;
import com.lingying.digitalhuman.schedule.mapper.AssetDigitalHumanMapper;
import com.lingying.digitalhuman.schedule.service.IAssetDigitalHumanService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * <p>
 * 数字人形象表 服务实现类
 * </p>
 *
 * @author codegen
 * @since 2026-05-12
 */
@Service
public class AssetDigitalHumanServiceImpl extends ServiceImpl<AssetDigitalHumanMapper, AssetDigitalHuman> implements IAssetDigitalHumanService {

    @Override
    public AssetDigitalHumanVo getVoById(Long digitalHumanId, Long userId) {
        return this.baseMapper.getVoById(digitalHumanId, userId);
    }
}
