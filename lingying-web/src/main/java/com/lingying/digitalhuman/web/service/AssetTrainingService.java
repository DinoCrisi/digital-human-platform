package com.lingying.digitalhuman.web.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lingying.digitalhuman.core.dto.*;
import com.lingying.digitalhuman.core.mq.MqProducer;
import com.lingying.digitalhuman.core.vo.AssetTrainingFolderVo;
import com.lingying.digitalhuman.core.vo.AssetTrainingVideoVo;
import com.lingying.digitalhuman.web.utils.SecurityUtils;
import jakarta.annotation.Resource;
import jakarta.validation.constraints.NotNull;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 训练视频相关服务方法
 */
@Slf4j
@Service
public class AssetTrainingService {

    @Resource
    IAssetTrainingFolderService folderService;
    @Resource
    IAssetTrainingVideoService trainingVideoService;
    @Resource
    MqProducer mqProducer;
    @Lazy
    @Resource
    private AssetTrainingService currentProxy;

    /**
     * 添加文件夹
     **/
    public void addFolder(AssetTrainingFolderSaveDto info) {
        folderService.addFolder(info);
    }

    /**
     * 删除文件夹
     **/
    @Transactional(rollbackFor = Exception.class)
    public void deleteFolder(AssetTrainingFolderDeleteDto info) {
        folderService.deleteFolder(info);
        trainingVideoService.removeByFolderId(info.getId());
    }

    /**
     * 更新文件夹信息
     **/
    public void updateFolder(AssetTrainingFolderUpdateDto info) {
        folderService.updateFolder(info);
    }

    /**
     * 文件夹分页列表
     **/
    public Page<AssetTrainingFolderVo> listFolder(AssetTrainingFolderQueryDto query) {
        query.setUserId(SecurityUtils.getUserId());
        return folderService.listFolder(query);
    }

    /**
     * 训练视频分页列表
     **/
    public Page<AssetTrainingVideoVo> listVideo(AssetTrainingVideoQueryDto query) {
        query.setUserId(SecurityUtils.getUserId());
        return trainingVideoService.listVideo(query);
    }

    /**
     * 添加视频
     **/
    public void addVideo(AssetTrainingVideoSaveDto info) {
        trainingVideoService.addVideo(info);
    }

    /**
     * 批量授权
     */
    public void videoBatchLicence(AssetTrainingFolderBatchLicenseDto info) {
        // 直接调用 videoService 里的批量授权方法，该方法会在事务提交后发 MQ
        trainingVideoService.videoBatchLicence(info);
        // 原有为了返回成功/失败数的同步逻辑已经不适合全异步架构了，这里只负责下发指令
        log.info(">>>> 文件夹批量授权指令已下发，folderId: {}。结果将由后台静默处理", info.getFolderId());
    }

    /**
     * 单个授权
     */
    @Transactional(rollbackFor = Exception.class)
    public String videoLicense(AssetTrainingFolderLicenseDto info) {
        return trainingVideoService.videoLicense(info);
    }

    /**
     * 删除视频
     **/
    public void deleteVideo(AssetTrainingVideoDeleteDto info) {
        trainingVideoService.deleteVideo(info);
    }

    /**
     * 编辑训练视频
     */
    public void editVideo(AssetTrainingVideoUpdateDto info) {
        trainingVideoService.editVideo(info);
    }

    /**
     * 训练视频失败后重试
     */
    public String retryVideo(AssetTrainingVideoRetryDto info) {
        return trainingVideoService.retryVideo(info);
    }

    /**
     * 寻找合适的训练视频（时长最长、已训练成功），含音色名、文件夹名
     */
    public AssetTrainingVideoVo findSuitableVideo(SuitableTrainingVideoFindDto info) {
        return trainingVideoService.findSuitableVideo(info);
    }
}