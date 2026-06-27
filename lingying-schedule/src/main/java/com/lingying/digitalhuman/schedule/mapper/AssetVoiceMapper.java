package com.lingying.digitalhuman.schedule.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lingying.digitalhuman.core.entity.AssetVoice;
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

    AssetVoice queryById(@Param("effectiveVoiceId") Long effectiveVoiceId);

    @Select("SELECT * FROM t_asset_voice WHERE id = #{id} LIMIT 1")
    AssetVoice selectByIdAny(@Param("id") Long id);
}
