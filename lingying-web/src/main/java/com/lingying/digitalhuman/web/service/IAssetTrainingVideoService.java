package com.lingying.digitalhuman.web.service;

import com.lingying.digitalhuman.common.enums.TrainingVideoEnum;
import com.lingying.digitalhuman.core.dto.*;
import com.lingying.digitalhuman.core.entity.AssetTrainingVideo;
import com.lingying.digitalhuman.core.vo.AssetTrainingVideoVo;
import com.baomidou.mybatisplus.extension.service.IService;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * <p>
 * 训练视频素材库表 服务类
 * </p>
 *
 * @author codegen
 * @since 2026-04-29
 */
public interface IAssetTrainingVideoService extends IService<AssetTrainingVideo> {

    /**
     * 训练视频分页列表
     */
    Page<AssetTrainingVideoVo> listVideo(AssetTrainingVideoQueryDto query);

    /**
     * 添加训练视频
     */
    void addVideo(AssetTrainingVideoSaveDto info);

    /**
     * 添加训练视频并返回主键（与 {@link #addVideo} 同一套逻辑）
     */
    Long addVideoReturnId(AssetTrainingVideoSaveDto info);

    /**
     * 批量授权
     */
    void videoBatchLicence(AssetTrainingFolderBatchLicenseDto info);

    /**
     * 更新训练视频状态
     * @param: videoId 视频ID
     * @param: currStatus 要更新的当前状态（用于数据库乐观锁）
     * @param: targetStatus 要更新的目标状态
     * @param: licensedVideoUrl 授权视频URL（为空不更新）
     * @return 更新结果 true 更新成功 false 更新失败
     * @since: 2026/5/6
     */
    boolean updateStatus(Long videoId, List<TrainingVideoEnum> currStatus, TrainingVideoEnum targetStatus,
                         String licensedVideoUrl);

    /**
     * 删除训练视频
     */
    void deleteVideo(AssetTrainingVideoDeleteDto info);

    /**
     * 根据视频ID获取视频信息
     * @param: videoId 视频ID
     * @since: 2026/5/6
     */
    AssetTrainingVideo queryById(Long videoId);

    /**
     * 按 ID 查询训练视频，忽略逻辑删除与 is_tmp（作品重试、续跑专用）。
     */
    AssetTrainingVideo queryByIdAny(Long videoId);

    /**
     * 同级文件夹下的视频数量
     * @param: folderId 文件夹ID
     * @since: 2026/5/6
     */
    long countVideo(Long folderId);

    /**
     * 单个视频授权
     * @param: info 授权视频信息
     * @since: 2026/5/8
     */
    String videoLicense(AssetTrainingFolderLicenseDto info);

    /**
     * 检查视频
     * @return 视频信息，如果视频不存在或不属于当前用户，则抛出异常
     **/
    AssetTrainingVideo checkVideo(Long videoId, Long folderId);

    /**
     * 选出合适的训练视频（文件夹内时长最长且已训练成功），含音色名、文件夹名
     */
    AssetTrainingVideoVo findSuitableVideo(SuitableTrainingVideoFindDto info);

    /**
     * 编辑训练视频
     */
    void editVideo(AssetTrainingVideoUpdateDto info);

    /**
     * 训练视频失败后重试
     */
    String retryVideo(AssetTrainingVideoRetryDto info);

    /**
     * 根据文件夹ID删除视频
     *
     * @param:
     * @since: 2026/5/13
     */
    void removeByFolderId(Long folderId);

    /**
     * 统计当前用户下、所属文件夹仍存在的训练视频数量（用于资产统计）
     */
    long countByUserWithExistingFolder(Long userId);
}
