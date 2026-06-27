package com.lingying.digitalhuman.web.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lingying.digitalhuman.core.dto.AssetVoiceQueryDto;
import com.lingying.digitalhuman.core.entity.AssetVoice;
import com.lingying.digitalhuman.core.vo.AssetVoiceVo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * <p>
 * 音色库表 Mapper 接口
 * </p>
 *
 * @author codegen
 * @since 2026-05-07
 */
@Mapper
public interface AssetVoiceMapper extends BaseMapper<AssetVoice> {

    /**
     * 音色列表
     *
     * @param:
     * @since: 2026/5/12
     */
    Page<AssetVoiceVo> listVoice(Page<Object> page, @Param("query") AssetVoiceQueryDto query);

    /**
     * 按主键查询，忽略逻辑删除（重试、续跑等需复用已清理的临时音色）。
     */
    @Select("SELECT * FROM t_asset_voice WHERE id = #{id} LIMIT 1")
    AssetVoice selectByIdAny(@Param("id") Long id);
}
