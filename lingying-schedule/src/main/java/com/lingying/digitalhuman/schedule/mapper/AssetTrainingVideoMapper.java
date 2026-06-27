package com.lingying.digitalhuman.schedule.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lingying.digitalhuman.core.entity.AssetTrainingVideo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * <p>
 * 训练视频素材库表 Mapper 接口
 * </p>
 *
 * @author codegen
 * @since 2026-04-30
 */
@Mapper
public interface AssetTrainingVideoMapper extends BaseMapper<AssetTrainingVideo> {

    @Select("SELECT * FROM t_asset_training_video WHERE id = #{id} LIMIT 1")
    AssetTrainingVideo selectByIdAny(@Param("id") Long id);
}
