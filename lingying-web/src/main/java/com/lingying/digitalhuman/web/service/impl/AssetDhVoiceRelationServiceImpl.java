package com.lingying.digitalhuman.web.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lingying.digitalhuman.common.constants.LockKeyConstants;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.core.entity.AssetDhVoiceRelation;
import com.lingying.digitalhuman.web.mapper.AssetDhVoiceRelationMapper;
import com.lingying.digitalhuman.web.service.IAssetDhVoiceRelationService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.lingying.digitalhuman.web.utils.SecurityUtils;
import jakarta.annotation.Resource;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * <p>
 * 数字人与音色绑定关系表 服务实现类
 * </p>
 *
 * @author codegen
 * @since 2026-05-15
 */
@Service
public class AssetDhVoiceRelationServiceImpl extends ServiceImpl<AssetDhVoiceRelationMapper, AssetDhVoiceRelation> implements IAssetDhVoiceRelationService {

    @Resource
    RedissonClient redissonClient;

    // 【修复】引入自身代理，解决事务范围小于锁范围的 Spring AOP 机制问题
    @Autowired
    @Lazy
    private AssetDhVoiceRelationServiceImpl self;

    @Override
    public void unbindVoice(List<Long> digitalHumanIds, Long voiceId, Long userId) {
        if (CollUtil.isEmpty(digitalHumanIds) || ObjUtil.hasEmpty(voiceId, userId)) {
            throw BusinessException.error("数字人解绑音色失败，缺失必要参数");
        }
        this.remove(new LambdaQueryWrapper<AssetDhVoiceRelation>()
                .eq(AssetDhVoiceRelation::getUserId, userId)
                .eq(AssetDhVoiceRelation::getVoiceId, voiceId)
                .in(AssetDhVoiceRelation::getDigitalHumanId, digitalHumanIds)
        );
    }

    // 注意：这里去掉了外部方法的 @Transactional
    @Override
    public void bindVoice(List<Long> dhIdList, Long voiceId, Long userId) {
        if (CollUtil.isEmpty(dhIdList) || ObjUtil.hasEmpty(voiceId, userId)) {
            throw BusinessException.error("数字人绑定音色失败，缺失必要参数");
        }

        // 【修复】防止上游传入重复ID导致数据库唯一索引报错
        List<Long> distinctDhIdList = dhIdList.stream().distinct().collect(Collectors.toList());

        RLock lock = redissonClient.getLock(LockKeyConstants.VOICE_OPERATOR.formatted(userId));

        try {
            boolean isLocked = lock.tryLock(3, TimeUnit.SECONDS);
            if (!isLocked) {
                throw BusinessException.error("操作太频繁，请稍后再试");
            }

            // 【修复】调用具有 @Transactional 的内部方法，确保先拿锁，再开启事务，提交事务后，再在外层释放锁
            self.executeBindVoiceWithTx(distinctDhIdList, voiceId, userId);

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw BusinessException.error("系统繁忙，绑定操作被中断");
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    @Override
    public void removeByDhId(Long digitalHumanId) {
        this.remove(new LambdaQueryWrapper<AssetDhVoiceRelation>()
                .eq(AssetDhVoiceRelation::getDigitalHumanId, digitalHumanId)
                .eq(AssetDhVoiceRelation::getUserId, SecurityUtils.getUserId())
        );
    }

    /**
     * 将实际的写库操作抽离并加上事务
     */
    @Transactional(rollbackFor = Exception.class)
    public void executeBindVoiceWithTx(List<Long> dhIdList, Long voiceId, Long userId) {
        List<AssetDhVoiceRelation> updateList = this.list(new LambdaQueryWrapper<AssetDhVoiceRelation>()
                .eq(AssetDhVoiceRelation::getUserId, userId)
                .in(AssetDhVoiceRelation::getDigitalHumanId, dhIdList)
        );

        Set<Long> existDhIds;
        if (CollUtil.isNotEmpty(updateList)) {
            existDhIds = updateList.stream().map(AssetDhVoiceRelation::getDigitalHumanId).collect(Collectors.toSet());
        } else {
            existDhIds = new HashSet<>();
        }

        List<AssetDhVoiceRelation> saveList = dhIdList.stream()
                .filter(id -> !existDhIds.contains(id))
                .map(dhId -> new AssetDhVoiceRelation()
                        .setUserId(userId)
                        .setVoiceId(voiceId)
                        .setDigitalHumanId(dhId)
                ).collect(Collectors.toList());

        if (CollUtil.isNotEmpty(saveList)) {
            this.saveBatch(saveList);
        }

        if (CollUtil.isNotEmpty(updateList)) {
            updateList.forEach(item -> item.setVoiceId(voiceId));
            this.updateBatchById(updateList);
        }
    }
}