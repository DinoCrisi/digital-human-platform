package com.lingying.digitalhuman.web.mapper;

import com.lingying.digitalhuman.core.dto.AssetTrainingVideoQueryDto;
import com.lingying.digitalhuman.core.entity.AssetTrainingVideo;
import com.lingying.digitalhuman.core.vo.AssetTrainingVideoVo;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * <p>
 * 训练视频素材库表 Mapper 接口
 * </p>
 *
 * @author codegen
 * @since 2026-04-29
 */
@Mapper
public interface AssetTrainingVideoMapper extends BaseMapper<AssetTrainingVideo> {

    /**
     * 统计用户下、所属文件夹仍存在的训练视频数量
     */
    long countByUserWithExistingFolder(@Param("userId") Long userId);

    /**
     * 训练视频列表（关联音色表取音色名）
     */
    List<AssetTrainingVideoVo> listVideo(@Param("query") AssetTrainingVideoQueryDto query);

    /**
     * 指定文件夹下训练成功且时长最长的训练视频（同长取最新更新），关联音色、文件夹名
     */
    AssetTrainingVideoVo findLongestTrainedVideoByFolder(@Param("folderId") Long folderId, @Param("userId") Long userId);

    /**
     * 按主键查询，忽略逻辑删除与 is_tmp 过滤（重试、续跑等需复用已清理的临时素材）。
     */
    @Select("SELECT * FROM t_asset_training_video WHERE id = #{id} LIMIT 1")
    AssetTrainingVideo selectByIdAny(@Param("id") Long id);
}
