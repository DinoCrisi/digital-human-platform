package com.lingying.digitalhuman.web.service;

import com.lingying.digitalhuman.core.dto.AssetTrainingFolderDeleteDto;
import com.lingying.digitalhuman.core.dto.AssetTrainingFolderQueryDto;
import com.lingying.digitalhuman.core.dto.AssetTrainingFolderSaveDto;
import com.lingying.digitalhuman.core.dto.AssetTrainingFolderUpdateDto;
import com.lingying.digitalhuman.core.entity.AssetTrainingFolder;
import com.baomidou.mybatisplus.extension.service.IService;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lingying.digitalhuman.core.vo.AssetTrainingFolderVo;

/**
 * <p>
 * 训练视频文件夹表 服务类
 * </p>
 *
 * @author codegen
 * @since 2026-04-29
 */
public interface IAssetTrainingFolderService extends IService<AssetTrainingFolder> {

    /**
     * 新增文件夹
     */
    void addFolder(AssetTrainingFolderSaveDto info);

    /**
     * 删除文件夹
     */
    void deleteFolder(AssetTrainingFolderDeleteDto info);

    /**
     * 更新文件夹
     */
    void updateFolder(AssetTrainingFolderUpdateDto info);

    /**
     * 用户文件夹分页列表
     */
    Page<AssetTrainingFolderVo> listFolder(AssetTrainingFolderQueryDto query);

    /**
     * 获取文件夹信息
     */
    AssetTrainingFolder queryById(Long folderId);

    /**
     * 获取当前用户在训练素材库下的默认文件夹 ID；不存在则创建（is_default=1）。
     */
    Long getOrCreateDefaultFolderId(Long userId);
}
