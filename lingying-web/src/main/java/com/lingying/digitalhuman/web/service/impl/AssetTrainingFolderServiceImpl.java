package com.lingying.digitalhuman.web.service.impl;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.lingying.digitalhuman.common.constants.LockKeyConstants;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.common.exception.IdempotentException;
import com.lingying.digitalhuman.core.dto.AssetTrainingFolderDeleteDto;
import com.lingying.digitalhuman.core.dto.AssetTrainingFolderQueryDto;
import com.lingying.digitalhuman.core.dto.AssetTrainingFolderSaveDto;
import com.lingying.digitalhuman.core.dto.AssetTrainingFolderUpdateDto;
import com.lingying.digitalhuman.core.entity.AssetTrainingFolder;
import com.lingying.digitalhuman.core.mapstruct.AssetTrainingFolderConvert;
import com.lingying.digitalhuman.core.vo.AssetTrainingFolderVo;
import com.lingying.digitalhuman.web.mapper.AssetTrainingFolderMapper;
import com.lingying.digitalhuman.web.service.IAssetTrainingFolderService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lingying.digitalhuman.web.service.IAssetTrainingVideoService;
import com.lingying.digitalhuman.web.utils.SecurityUtils;
import jakarta.annotation.Resource;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * <p>
 * 训练视频文件夹表 服务实现类
 * </p>
 *
 * @since 2026-04-29
 */
@Service
public class AssetTrainingFolderServiceImpl extends ServiceImpl<AssetTrainingFolderMapper, AssetTrainingFolder> implements IAssetTrainingFolderService {

    private static final int DEFAULT_FOLDER_YES = 1;

    @Resource
    RedissonClient redissonClient;

    @Resource
    AssetTrainingFolderConvert convert;

    @Lazy
    @Resource
    IAssetTrainingVideoService trainingVideoService;

    @Override
    public void addFolder(AssetTrainingFolderSaveDto info) {
        AssetTrainingFolder entity = convert.toEntity(info);
        long userId = SecurityUtils.getUserId();
        String name = entity.getName();

        RLock lock = redissonClient.getLock(LockKeyConstants.ADD_FOLDER.formatted(userId, name));

        if (!lock.tryLock()) {
            throw new IdempotentException("该名称的文件夹正在创建中，请勿重复操作");
        }
        try {
            long count = this.count(new LambdaQueryWrapper<AssetTrainingFolder>()
                    .eq(AssetTrainingFolder::getName, name)
                    .eq(AssetTrainingFolder::getUserId, userId)
            );
            if (count > 0) {
                throw BusinessException.error("文件夹名称已存在，请更换名称");
            }
            entity.setIsDefault(0);
            this.save(entity);
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    @Transactional(rollbackFor = Exception.class)
    @Override
    public void deleteFolder(AssetTrainingFolderDeleteDto info) {
        Long id = info.getId();
        Long userId = SecurityUtils.getUserId();

        AssetTrainingFolder folder = this.getById(id);
        if (folder == null || !ObjUtil.equals(folder.getUserId(), userId)) {
            throw BusinessException.error("删除失败，文件夹不存在或无权操作");
        }
        if (ObjUtil.equals(folder.getIsDefault(), DEFAULT_FOLDER_YES)) {
            throw BusinessException.error("默认文件夹不可删除");
        }

        this.removeById(id);
    }

    @Override
    public void updateFolder(AssetTrainingFolderUpdateDto info) {
        Long id = info.getId();
        String name = info.getName().trim();
        long userId = SecurityUtils.getUserId();

        AssetTrainingFolder folder = this.getById(id);
        if (folder == null || !ObjUtil.equals(folder.getUserId(), userId)) {
            throw BusinessException.error("更新失败，文件夹不存在或无权操作");
        }
        // 默认文件夹允许编辑名称，但不允许通过本接口修改 isDefault

        String lockKey = LockKeyConstants.UPDATE_FOLDER.formatted(userId, name);

        RLock lock = redissonClient.getLock(lockKey);

        if (!lock.tryLock()) {
            throw new IdempotentException("该文件夹正在操作中，请勿重复点击");
        }

        try {
            long count = this.count(new LambdaQueryWrapper<AssetTrainingFolder>()
                    .eq(AssetTrainingFolder::getName, name)
                    .eq(AssetTrainingFolder::getUserId, userId)
                    .ne(AssetTrainingFolder::getId, id)
            );
            if (count > 0) {
                throw BusinessException.error("文件夹名称已存在，请更换名称");
            }

            boolean updated = this.update(new LambdaUpdateWrapper<AssetTrainingFolder>()
                    .eq(AssetTrainingFolder::getId, id)
                    .eq(AssetTrainingFolder::getUserId, userId)
                    .set(AssetTrainingFolder::getName, name));
            if (!updated) {
                throw BusinessException.error("更新失败，文件夹可能已被删除");
            }

        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    @Override
    public Page<AssetTrainingFolderVo> listFolder(AssetTrainingFolderQueryDto query) {
        return this.baseMapper.listFolder(query.toPage(), query);
    }

    @Override
    public AssetTrainingFolder queryById(Long folderId) {
        return this.getById(folderId);
    }

    @Transactional(rollbackFor = Exception.class)
    @Override
    public Long getOrCreateDefaultFolderId(Long userId) {
        AssetTrainingFolder existing = this.getOne(new LambdaQueryWrapper<AssetTrainingFolder>()
                .eq(AssetTrainingFolder::getUserId, userId)
                .eq(AssetTrainingFolder::getIsDefault, DEFAULT_FOLDER_YES)
                .last("LIMIT 1"));
        if (existing != null) {
            return existing.getId();
        }
        RLock lock = redissonClient.getLock(LockKeyConstants.DEFAULT_TRAINING_FOLDER_INIT.formatted(userId));
        boolean locked = false;
        try {
            locked = lock.tryLock(5, 30, TimeUnit.SECONDS);
            if (!locked) {
                throw BusinessException.error("默认文件夹初始化中，请稍后重试");
            }
            existing = this.getOne(new LambdaQueryWrapper<AssetTrainingFolder>()
                    .eq(AssetTrainingFolder::getUserId, userId)
                    .eq(AssetTrainingFolder::getIsDefault, DEFAULT_FOLDER_YES)
                    .last("LIMIT 1"));
            if (existing != null) {
                return existing.getId();
            }
            AssetTrainingFolder folder = new AssetTrainingFolder();
            folder.setUserId(userId);
            folder.setName("默认文件夹");
            folder.setIsDefault(DEFAULT_FOLDER_YES);
            this.save(folder);
            return folder.getId();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw BusinessException.error("初始化默认文件夹被中断，请稍后重试");
        } finally {
            if (locked && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }
}