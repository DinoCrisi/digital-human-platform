package com.lingying.digitalhuman.web.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lingying.digitalhuman.core.dto.DigitalHumanQueryDto;
import com.lingying.digitalhuman.core.entity.AssetDigitalHuman;
import com.lingying.digitalhuman.core.vo.AssetDigitalHumanVo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * <p>
 * 数字人形象表 Mapper 接口
 * </p>
 *
 * @author codegen
 * @since 2026-05-11
 */
@Mapper
public interface AssetDigitalHumanMapper extends BaseMapper<AssetDigitalHuman> {

    /**
     * 数字人列表查询
     *
     * @param:
     * @since: 2026/5/12
     */
    Page<AssetDigitalHumanVo> dhList(Page page, @Param("query") DigitalHumanQueryDto query);

    /**
     * 根据音色查询数字人
     * @param:
     * @since: 2026/5/15
     */
    List<AssetDigitalHumanVo> listByVoiceId(@Param("voiceId") Long voiceId, @Param("userId") Long userId);


    /**
     * 获取数字人信息（带当前用户绑定音色ID）
     * @param:
     * @since: 2026/5/15
     */
    AssetDigitalHumanVo getVoById(@Param("id") Long id, @Param("userId") Long userId);

    /**
     * 推荐数字人
     *
     * @param userId
     * @param:
     * @since: 2026/5/15
     */
    List<AssetDigitalHumanVo> recommendDh(Long userId);
}
