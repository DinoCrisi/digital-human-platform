package com.lingying.digitalhuman.web.service.impl;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.common.enums.AssetTrainingVideoOrderByEnum;
import com.lingying.digitalhuman.common.enums.TrainingVideoEnum;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.common.exception.IdempotentException;
import com.lingying.digitalhuman.core.dto.*;
import com.lingying.digitalhuman.core.entity.AssetTrainingFolder;
import com.lingying.digitalhuman.core.entity.AssetTrainingVideo;
import com.lingying.digitalhuman.core.json.FailReasonCodec;
import com.lingying.digitalhuman.core.mapstruct.AssetTrainingVideoConvert;
import com.lingying.digitalhuman.core.mq.MqProducer;
import com.lingying.digitalhuman.core.mq.msg.LicenseTaskPayload;
import com.lingying.digitalhuman.core.util.TrainingAssetNameUtils;
import com.lingying.digitalhuman.core.vo.AssetTrainingVideoVo;
import com.lingying.digitalhuman.web.mapper.AssetTrainingVideoMapper;
import com.lingying.digitalhuman.web.service.IAssetTrainingFolderService;
import com.lingying.digitalhuman.web.service.IAssetTrainingVideoService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lingying.digitalhuman.web.utils.SecurityUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * <p>
 * 训练视频素材库表 服务实现类
 * </p>
 */
@Slf4j
@Service
public class AssetTrainingVideoServiceImpl extends ServiceImpl<AssetTrainingVideoMapper, AssetTrainingVideo> implements IAssetTrainingVideoService {

    @Resource
    AssetTrainingVideoConvert convert;
    @Lazy
    @Resource
    IAssetTrainingFolderService folderService;
    @Resource
    RedissonClient redisson;
    @Resource
    MqProducer mqProducer;

    @Override
    public Page<AssetTrainingVideoVo> listVideo(AssetTrainingVideoQueryDto query) {
        query.setUserId(SecurityUtils.getUserId());
        query.setOrderBy(resolveOrderBy(query.getOrderBy()).getCode());
        List<AssetTrainingVideoVo> records = baseMapper.listVideo(query);
        if (records == null) {
            records = new ArrayList<>();
        }
        records.forEach(vo -> {
            fillUserFriendlyError(vo);
            vo.setName(TrainingAssetNameUtils.toDisplayTrainingVideoName(vo.getName()));
            vo.setVoiceName(TrainingAssetNameUtils.toDisplayVoiceName(vo.getVoiceName()));
        });
        long total = records.size();
        Page<AssetTrainingVideoVo> page = new Page<>(1, total > 0 ? total : 1, total);
        page.setRecords(records);
        return page;
    }

    private AssetTrainingVideoOrderByEnum resolveOrderBy(Integer orderBy) {
        try {
            return AssetTrainingVideoOrderByEnum.fromCode(orderBy);
        } catch (IllegalArgumentException e) {
            throw BusinessException.error(e.getMessage());
        }
    }

    @Transactional(rollbackFor = Exception.class)
    @Override
    public void addVideo(AssetTrainingVideoSaveDto info) {
        addVideoReturnId(info);
    }

    @Transactional(rollbackFor = Exception.class)
    @Override
    public Long addVideoReturnId(AssetTrainingVideoSaveDto info) {
        AssetTrainingVideo entity = convert.toEntity(info);
        String name = entity.getName();
        Long folderId = entity.getFolderId();
        Long userId = SecurityUtils.getUserId();

        AssetTrainingFolder folder = folderService.queryById(folderId);
        if (folder == null || !ObjUtil.equal(folder.getUserId(), userId)) {
            throw BusinessException.error("文件夹不存在或无权操作");
        }

        RLock lock = redisson.getLock("lingying:video:name:%s:%s:%s".formatted(userId, folderId, name));
        if (!lock.tryLock()) {
            throw new IdempotentException("该视频正在保存中，请勿重复操作");
        }

        try {
            long count = this.count(new LambdaQueryWrapper<AssetTrainingVideo>()
                    .eq(AssetTrainingVideo::getName, name)
                    .eq(AssetTrainingVideo::getFolderId, folderId)
                    .eq(AssetTrainingVideo::getUserId, userId)
            );
            if (count > 0) {
                throw BusinessException.error("该文件夹下视频名称已存在，请更换名称");
            }
            entity.setStatus(TrainingVideoEnum.AUTH_SUCCESS.code);
            entity.setTrainingStatus(0);
            entity.setIsTmp(entity.getIsTmp() == null ? 0 : entity.getIsTmp());
            if (StrUtil.isBlank(entity.getDhProviderCode())) {
                entity.setDhProviderCode(com.lingying.digitalhuman.common.enums.DigitalHumanProviderCodeEnum
                        .defaultProvider().getCode());
            }
            this.save(entity);

            Long videoId = entity.getId();
            enqueueTrainingVideoTaskAfterCommit(videoId, String.valueOf(videoId), true, SecurityUtils.getSseId());
            return videoId;
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    @Transactional(rollbackFor = Exception.class)
    @Override
    public void videoBatchLicence(AssetTrainingFolderBatchLicenseDto info) {
        Long folderId = info.getFolderId();
        Long userId = SecurityUtils.getUserId();
        List<Long> videoIds = info.getVideoIds();

        AssetTrainingFolder folder = folderService.queryById(folderId);
        if (folder == null || !ObjUtil.equal(folder.getUserId(), userId)) {
            throw BusinessException.error("文件夹不存在或无权操作");
        }

        String licensedVideoUrl = StrUtil.isNotEmpty(info.getLicenceVideoUrl()) ? info.getLicenceVideoUrl() : folder.getLicensedVideoUrl();
        // 专门用来存储当前线程真正抢到（状态更新成功）的视频ID
        List<Long> successLockedIds = new ArrayList<>();

        for (Long videoId : videoIds) {
            boolean updated = this.update(new LambdaUpdateWrapper<AssetTrainingVideo>()
                    .set(AssetTrainingVideo::getStatus, TrainingVideoEnum.AUTH_SUCCESS.code)
                    .set(AssetTrainingVideo::getLicensedVideoUrl, licensedVideoUrl)
                    .eq(AssetTrainingVideo::getId, videoId)
                    .in(AssetTrainingVideo::getStatus, Arrays.asList(
                            TrainingVideoEnum.UNAUTHORIZED.code,
                            TrainingVideoEnum.AUTH_FAILED.code,
                            TrainingVideoEnum.AUTHORIZING.code
                    ))
            );

            if (updated) {
                successLockedIds.add(videoId);
            }
        }

        if (successLockedIds.isEmpty()) {
            return;
        }

        String sseId = SecurityUtils.getSseId();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                for (Long videoId : successLockedIds) {
                    enqueueTrainingVideoTask(videoId, IdUtil.fastSimpleUUID(), true, sseId);
                }
            }
        });
    }

    @Override
    public boolean updateStatus(Long videoId, List<TrainingVideoEnum> currStatus, TrainingVideoEnum targetStatus,
                                String licensedVideoUrl) {
        List<Integer> currCodes = currStatus.stream().map(e -> e.code).collect(Collectors.toList());

        return this.update(new LambdaUpdateWrapper<AssetTrainingVideo>()
                .set(AssetTrainingVideo::getStatus, targetStatus.code)
                .set(StrUtil.isNotEmpty(licensedVideoUrl), AssetTrainingVideo::getLicensedVideoUrl, licensedVideoUrl)
                .eq(AssetTrainingVideo::getId, videoId)
                .in(AssetTrainingVideo::getStatus, currCodes)
        );
    }

    @Override
    public void deleteVideo(AssetTrainingVideoDeleteDto info) {
        Long videoId = info.getId();
        Long userId = SecurityUtils.getUserId();

        AssetTrainingVideo video = this.queryById(videoId);
        if (video == null || !ObjUtil.equal(video.getUserId(), userId)) {
            throw BusinessException.error("视频不存在或无权操作");
        }

        this.removeById(videoId);
    }

    @Override
    public AssetTrainingVideo queryById(Long videoId) {
        return this.getOne(new LambdaQueryWrapper<AssetTrainingVideo>()
                .eq(AssetTrainingVideo::getId, videoId)
                .eq(AssetTrainingVideo::getIsTmp, 0)
                .last("LIMIT 1"));
    }

    @Override
    public AssetTrainingVideo queryByIdAny(Long videoId) {
        if (videoId == null) {
            return null;
        }
        return baseMapper.selectByIdAny(videoId);
    }

    @Override
    public long countVideo(Long folderId) {
        return this.count(new LambdaQueryWrapper<AssetTrainingVideo>()
                .eq(AssetTrainingVideo::getFolderId, folderId)
                .eq(AssetTrainingVideo::getIsTmp, 0)
        );
    }

    @Override
    public String videoLicense(AssetTrainingFolderLicenseDto info) {
        Long folderId = info.getFolderId();
        Long videoId = info.getVideoId();
        String licensedVideoUrl = info.getLicensedVideoUrl();

        checkVideo(videoId, folderId);

        // 使用前端传入的 SSE ID（如果是批量授权则为 null，生成新UUID）
        String taskId = String.valueOf(videoId);

        try {
            boolean isSuccess = this.updateStatus(
                    videoId,
                    List.of(TrainingVideoEnum.UNAUTHORIZED, TrainingVideoEnum.AUTH_FAILED, TrainingVideoEnum.AUTHORIZING),
                    TrainingVideoEnum.AUTH_SUCCESS,
                    licensedVideoUrl
            );
            if (!isSuccess) {
                throw BusinessException.error("视频状态不可流转或已在处理中");
            }

            enqueueTrainingVideoTaskAfterCommit(videoId, taskId, true, SecurityUtils.getSseId());
            return taskId;

        } catch (BusinessException be) {
            throw be;
        } catch (Exception e) {
            log.error("提交训练任务失败, videoId: {}", videoId, e);
            throw BusinessException.error("提交任务失败，系统异常");
        }
    }

    @Override
    public AssetTrainingVideo checkVideo(Long videoId, Long folderId) {
        AssetTrainingVideo video = this.queryById(videoId);
        if (video == null
                || ObjUtil.notEqual(SecurityUtils.getUserId(), video.getUserId())
                || ObjUtil.notEqual(folderId, video.getFolderId())
        ) {
            throw BusinessException.error("视频不存在或归属错误");
        }
        return video;
    }

    @Override
    public AssetTrainingVideoVo findSuitableVideo(SuitableTrainingVideoFindDto info) {
        Long folderId = info.getFolderId();
        if (folderId == null) {
            throw BusinessException.error("请选择训练视频文件夹");
        }

        AssetTrainingVideoVo selected = baseMapper.findLongestTrainedVideoByFolder(
                folderId,
                SecurityUtils.getUserId()
        );

        if (selected == null) {
            throw BusinessException.error("该文件夹下没有可用的训练视频，请先上传并训练视频");
        }

        fillUserFriendlyError(selected);
        return selected;
    }

    private void fillUserFriendlyError(AssetTrainingVideoVo vo) {
        if (vo == null) {
            return;
        }
        String userReason = FailReasonCodec.resolveUserReason(vo.getErrorMsg());
        vo.setUserErrorMsg(userReason);
        // 兼容前端旧字段读取
        vo.setErrorMsg(userReason);
    }

    @Override
    public void editVideo(AssetTrainingVideoUpdateDto info) {
        Long id = info.getId();
        String name = info.getName() == null ? null : info.getName().trim();
        AssetTrainingVideo video = this.queryById(id);
        if (video == null || ObjUtil.notEqual(SecurityUtils.getUserId(), video.getUserId())) {
            throw BusinessException.error("训练视频不存在或无权操作");
        }
        if (!ObjUtil.equal(name, video.getName())) {
            long count = this.count(new LambdaQueryWrapper<AssetTrainingVideo>()
                    .eq(AssetTrainingVideo::getName, name)
                    .eq(AssetTrainingVideo::getFolderId, video.getFolderId())
                    .eq(AssetTrainingVideo::getUserId, video.getUserId())
                    .ne(AssetTrainingVideo::getId, id));
            if (count > 0) {
                throw BusinessException.error("该文件夹下视频名称已存在，请更换名称");
            }
        }
        boolean update = this.update(new LambdaUpdateWrapper<AssetTrainingVideo>()
                .eq(AssetTrainingVideo::getId, id)
                .eq(AssetTrainingVideo::getName, video.getName())
                .set(AssetTrainingVideo::getName, name)
        );
        if (!update) {
            throw BusinessException.error("存在并行操作，请刷新页面后重试");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    @Override
    public String retryVideo(AssetTrainingVideoRetryDto info) {
        Long videoId = info.getVideoId();
        Long userId = SecurityUtils.getUserId();
        AssetTrainingVideo video = this.queryById(videoId);
        if (video == null || ObjUtil.notEqual(userId, video.getUserId())) {
            throw BusinessException.error("训练视频不存在或无权操作");
        }
//
//        if (!ObjUtil.equals(video.getStatus(), TrainingVideoEnum.AUTH_SUCCESS.code)) {
//            throw BusinessException.error("当前训练视频未授权成功，无法重试训练");
//        }

        Integer trainingStatus = video.getTrainingStatus();
        if (ObjUtil.equals(trainingStatus, 1)) {
            throw BusinessException.error("训练视频已训练成功，无需重试");
        }
        if (ObjUtil.equals(trainingStatus, 0)) {
            throw BusinessException.error("训练视频正在训练中，请勿重复提交");
        }
        if (!ObjUtil.equals(trainingStatus, 2)) {
            throw BusinessException.error("训练视频当前状态不支持重试");
        }

        boolean updated = this.update(new LambdaUpdateWrapper<AssetTrainingVideo>()
                .eq(AssetTrainingVideo::getId, videoId)
                .eq(AssetTrainingVideo::getUserId, userId)
                .eq(AssetTrainingVideo::getTrainingStatus, 2)
                .set(AssetTrainingVideo::getTrainingStatus, 0)
                .set(AssetTrainingVideo::getErrorMsg, null)
                .set(AssetTrainingVideo::getThirdpartyId, null)
        );
        if (!updated) {
            throw BusinessException.error("重试失败：训练视频状态已变更，请刷新后重试");
        }

        String taskId = String.valueOf(videoId);
        String sseId = StrUtil.blankToDefault(info.getSseId(), SecurityUtils.getSseId());
        enqueueTrainingVideoTaskAfterCommit(videoId, taskId, true, sseId);
        return taskId;
    }

    private void enqueueTrainingVideoTaskAfterCommit(Long videoId, String taskId, boolean needNotify, String sseId) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                enqueueTrainingVideoTask(videoId, taskId, needNotify, sseId);
            }
        });
    }

    private void enqueueTrainingVideoTask(Long videoId, String taskId, boolean needNotify, String sseId) {
        try {
            LicenseTaskPayload payload = new LicenseTaskPayload();
            payload.setTaskId(taskId);
            payload.setVideoId(videoId);
            payload.setNeedNotify(needNotify);
            payload.setSseId(sseId);
            mqProducer.send(MqTopicConstants.TRAINING_VIDEO_TASK, JSON.toJSONString(payload));
            log.info(">>>> 已投递训练视频任务, videoId={}, taskId={}", videoId, taskId);
        } catch (Exception ex) {
            log.error("事务已提交，但投递训练视频 MQ 失败, videoId={}", videoId, ex);
        }
    }

    @Override
    public void removeByFolderId(Long folderId) {
        this.remove(new LambdaQueryWrapper<AssetTrainingVideo>()
                .eq(AssetTrainingVideo::getFolderId, folderId)
                .eq(AssetTrainingVideo::getIsTmp, 0));
    }

    @Override
    public long countByUserWithExistingFolder(Long userId) {
        return baseMapper.countByUserWithExistingFolder(userId);
    }
}