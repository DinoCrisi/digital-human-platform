package com.lingying.digitalhuman.web.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lingying.digitalhuman.core.dto.AssetTrainingFolderQueryDto;
import com.lingying.digitalhuman.core.entity.AssetTrainingFolder;
import com.lingying.digitalhuman.core.vo.AssetTrainingFolderVo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * <p>
 * 训练视频文件夹表 Mapper 接口
 * </p>
 *
 * @author codegen
 * @since 2026-04-29
 */
@Mapper
public interface AssetTrainingFolderMapper extends BaseMapper<AssetTrainingFolder> {

    /**
     * 用户文件夹分页列表
     */
    Page<AssetTrainingFolderVo> listFolder(Page<?> page, @Param("query") AssetTrainingFolderQueryDto query);

}
