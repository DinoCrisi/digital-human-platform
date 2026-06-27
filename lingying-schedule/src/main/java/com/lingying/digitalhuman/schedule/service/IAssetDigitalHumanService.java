package com.lingying.digitalhuman.schedule.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.lingying.digitalhuman.core.entity.AssetDigitalHuman;
import com.lingying.digitalhuman.core.vo.AssetDigitalHumanVo;

/**
 * <p>
 * 数字人形象表 服务类
 * </p>
 *
 * @author codegen
 * @since 2026-05-12
 */
public interface IAssetDigitalHumanService extends IService<AssetDigitalHuman> {


    AssetDigitalHumanVo getVoById(Long digitalHumanId, Long userId);
}
