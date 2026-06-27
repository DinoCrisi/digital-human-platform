package com.lingying.digitalhuman.schedule.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lingying.digitalhuman.core.entity.AssetDigitalHuman;
import com.lingying.digitalhuman.core.vo.AssetDigitalHumanVo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * <p>
 * 数字人形象表 Mapper 接口
 * </p>
 *
 * @author codegen
 * @since 2026-05-12
 */
@Mapper
public interface AssetDigitalHumanMapper extends BaseMapper<AssetDigitalHuman> {

    /**
     * 获取数字人信息（带当前用户绑定音色ID）
     * @param:
     * @since: 2026/5/15
     */
    AssetDigitalHumanVo getVoById(@Param("id") Long id, @Param("userId") Long userId);
}
