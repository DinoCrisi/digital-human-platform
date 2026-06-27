package com.lingying.digitalhuman.schedule.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lingying.digitalhuman.core.entity.AssetDhUseCount;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * <p>
 * 数字人使用次数统计 Mapper 接口
 * </p>
 *
 * @author codegen
 * @since 2026-05-15
 */
@Mapper
public interface AssetDhUseCountMapper extends BaseMapper<AssetDhUseCount> {

    /**
     * 批量 Upsert（存在则更新，不存在则插入）数字人使用次数
     * @param list 聚合后的数据集合
     */
    void batchUpsertUseCount(@Param("list") List<AssetDhUseCount> list);
}
