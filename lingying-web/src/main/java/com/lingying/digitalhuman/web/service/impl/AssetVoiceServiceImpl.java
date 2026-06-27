package com.lingying.digitalhuman.web.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.lingying.digitalhuman.common.constants.LockKeyConstants;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.common.enums.VoiceTrainingStatus;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.core.dto.*;
import com.lingying.digitalhuman.core.entity.AssetDigitalHuman;
import com.lingying.digitalhuman.core.entity.AssetVoice;
import com.lingying.digitalhuman.core.mapstruct.AssetVoiceConvert;
import com.lingying.digitalhuman.core.mq.MqProducer;
import com.lingying.digitalhuman.core.mq.msg.VoiceTrainingTaskPayload;
import com.lingying.digitalhuman.core.vo.AssetDigitalHumanVo;
import com.lingying.digitalhuman.core.vo.AssetVoiceVo;
import com.lingying.digitalhuman.core.util.TrainingAssetNameUtils;
import com.lingying.digitalhuman.web.mapper.AssetVoiceMapper;
import com.lingying.digitalhuman.web.service.IAssetDigitalHumanService;
import com.lingying.digitalhuman.web.service.IAssetVoiceService;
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

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * <p>
 * 音色库表 服务实现类
 * </p>
 *
 * @author codegen
 * @since 2026-05-07
 */
@Slf4j
@Service
public class AssetVoiceServiceImpl extends ServiceImpl<AssetVoiceMapper, AssetVoice> implements IAssetVoiceService {

    @Resource
    AssetVoiceConvert convert;
    @Resource
    MqProducer mqProducer;
    @Lazy
    @Resource
    IAssetDigitalHumanService digitalHumanService;
    @Resource
    RedissonClient redissonClient;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addVoice(AssetVoiceSaveDto info) {
        Long userId = SecurityUtils.getUserId();
        AssetVoice entity = convert.toEntity(info);
        entity.setName(StrUtil.trim(entity.getName()));
        assertVoiceNameAvailable(userId, entity.getName(), null);
        entity.setStatus(1);
        entity.setIsPublic(0);
        entity.setIsTmp(entity.getIsTmp() == null ? 0 : entity.getIsTmp());
        entity.setUserId(userId);
        this.save(entity);
        Long id = entity.getId();
        String taskId = String.valueOf(id);
        // 音色不再需要训练
        /*VoiceTrainingTaskPayload payload = new VoiceTrainingTaskPayload();
        payload.setTaskId(taskId);
        payload.setVoiceId(id);
        payload.setSseId(SecurityUtils.getSseId());
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                mqProducer.send(MqTopicConstants.TRAINING_VOICE_TASK, JSON.toJSONString(payload));
            }
        });*/
    }

    @Override
    public Page<AssetVoiceVo> listVoice(AssetVoiceQueryDto query) {
        query.setUserId(SecurityUtils.getUserId());
        Page<AssetVoiceVo> page = this.baseMapper.listVoice(query.toPage(), query);
        if (page != null && CollUtil.isNotEmpty(page.getRecords())) {
            page.getRecords().forEach(vo ->
                    vo.setName(TrainingAssetNameUtils.toDisplayVoiceName(vo.getName())));
        }
        return page;
    }

    @Override
    public void editVoice(AssetVoiceUpdateDto info) {
        Long id = info.getId();
        String name = info.getName() == null ? null : info.getName().trim();
        Long userId = SecurityUtils.getUserId();
        AssetVoice voice = this.getById(id);
        if (voice == null || Objects.equals(voice.getIsTmp(), 1)) {
            throw BusinessException.error("音色不存在或已被删除");
        }
        if (ObjUtil.notEqual(voice.getUserId(), userId)) {
            throw BusinessException.error("音色不存在或无权操作");
        }
        if (!ObjUtil.equal(name, voice.getName())) {
            assertVoiceNameAvailable(userId, name, id);
        }
        boolean updated = this.lambdaUpdate()
                .eq(AssetVoice::getId, id)
                .eq(AssetVoice::getName, voice.getName())
                .set(AssetVoice::getName, name)
                .update();
        if (!updated) {
            throw BusinessException.error("存在并行操作，请刷新页面后重试");
        }
    }

    /**
     * 同一用户下非临时音色名称不可重复（与列表展示范围一致，排除 is_tmp=1）。
     */
    private void assertVoiceNameAvailable(Long userId, String name, Long excludeId) {
        if (StrUtil.isBlank(name)) {
            return;
        }
        LambdaQueryWrapper<AssetVoice> wrapper = new LambdaQueryWrapper<AssetVoice>()
                .eq(AssetVoice::getUserId, userId)
                .eq(AssetVoice::getName, name)
                .and(w -> w.eq(AssetVoice::getIsTmp, 0).or().isNull(AssetVoice::getIsTmp));
        if (excludeId != null) {
            wrapper.ne(AssetVoice::getId, excludeId);
        }
        if (this.count(wrapper) > 0) {
            throw BusinessException.error("音色名称已存在，请更换名称");
        }
    }

    // 【修复】去掉了外部的 @Transactional 注解，因为内部只有 removeById 这一条写操作，本身自带单条写事务。
    // 如果加了 @Transactional，由于这里外层是获取了分布式锁，依然会产生事务提交在锁释放之后的并发幻读问题。
    @Override
    public void deleteVoice(AssetVoiceDeleteDto info) {
        Long id = info.getId();
        RLock lock = redissonClient.getLock(LockKeyConstants.VOICE_OPERATOR.formatted(SecurityUtils.getUserId()));
        boolean isLocked = false;
        try {
            isLocked = lock.tryLock(2, TimeUnit.SECONDS);
            if (!isLocked) {
                throw BusinessException.error("操作过于频繁，请稍后重试");
            }
            AssetVoice voice = this.getById(id);
            if (voice == null || Objects.equals(voice.getIsTmp(), 1)) {
                throw BusinessException.error("音色不存在或已被删除");
            }
            if (ObjUtil.notEqual(voice.getUserId(), SecurityUtils.getUserId())) {
                throw BusinessException.error("当前用户无法删除该音色");
            }

            List<AssetDigitalHumanVo> humans = digitalHumanService.listByVoiceId(id);
            if (CollUtil.isNotEmpty(humans)) {
                throw BusinessException.error("音色需解绑所有数字人才可删除");
            }
            this.removeById(id);
        } catch (InterruptedException e) {
            log.error("删除音色操作获取锁异常，音色ID：{}，异常：{}", id, e.getMessage(), e);
            Thread.currentThread().interrupt();
            throw BusinessException.error("操作被中断，请稍后重试");
        } finally {
            if (isLocked && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    @Override
    public void bindDigitalHuman(AssetVoiceBindDto info) {
        Long id = info.getId();
        Set<Long> digitalHumanIds = info.getDigitalHumanIds();
        RLock lock = redissonClient.getLock(LockKeyConstants.VOICE_OPERATOR.formatted(SecurityUtils.getUserId()));
        boolean isLocked = false;
        try {
            isLocked = lock.tryLock(2, TimeUnit.SECONDS);
            if (!isLocked) {
                throw BusinessException.error("操作过于频繁，请稍后重试");
            }
            AssetVoice voice = this.getById(id);
            if (voice == null || !isVoiceAccessible(voice, SecurityUtils.getUserId())) {
                throw BusinessException.error("音色不存在或无权使用");
            }
            /*if (ObjUtil.notEqual(voice.getStatus(), 1)) {
                throw BusinessException.error("当前音色未完成训练，无法绑定数字人");
            }*/
            digitalHumanService.bindVoice(id, digitalHumanIds);
        } catch (InterruptedException e) {
            log.error("绑定数字人操作获取锁异常，音色ID：{}，异常：{}", id, e.getMessage(), e);
            Thread.currentThread().interrupt();
            throw BusinessException.error("操作被中断，请稍后重试");
        } finally {
            if (isLocked && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    @Override
    public void unbindDigitalHuman(AssetVoiceUnbindDto info) {
        Long id = info.getId();
        Long digitalHumanId = info.getDigitalHumanId();
        RLock lock = redissonClient.getLock(LockKeyConstants.VOICE_OPERATOR.formatted(SecurityUtils.getUserId()));
        boolean isLocked = false;
        try {
            isLocked = lock.tryLock(2, TimeUnit.SECONDS);
            if (!isLocked) {
                throw BusinessException.error("操作过于频繁，请稍后重试");
            }
            AssetVoice voice = this.getById(id);
            if (voice == null || !isVoiceAccessible(voice, SecurityUtils.getUserId())) {
                throw BusinessException.error("音色不存在或无权使用");
            }
            digitalHumanService.unbindVoice(id, digitalHumanId);
        } catch (InterruptedException e) {
            log.error("解绑数字人操作获取锁异常，音色ID：{}，数字人ID：{}，异常：{}", id, digitalHumanId, e.getMessage(), e);
            Thread.currentThread().interrupt();
            throw BusinessException.error("操作被中断，请稍后重试");
        } finally {
            if (isLocked && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    @Override
    public AssetVoice queryByIdAny(Long voiceId) {
        if (voiceId == null) {
            return null;
        }
        return baseMapper.selectByIdAny(voiceId);
    }

    @Override
    public AssetVoice checkVoice(Long voiceId) {
        AssetVoice voice = this.getById(voiceId);
        if (voice == null || !isVoiceAccessible(voice, SecurityUtils.getUserId())) {
            throw BusinessException.error("音色不存在或无权使用");
        }
       /* if (voice.getStatus() == null || voice.getStatus() != 1) {
            throw BusinessException.error("音色未完成训练无法使用");
        }
        VoiceTrainingStatus status = VoiceTrainingStatus.fromCode(voice.getStatus());
        if (status == VoiceTrainingStatus.TRAINING) {
            throw BusinessException.error("选择的音色未完成训练，无法使用");
        } else if (status == VoiceTrainingStatus.FAILURE) {
            throw BusinessException.error("选择的音色训练失败，无法使用");
        }
        String thirdpartyId = voice.getThirdpartyId();
        if (StrUtil.isEmpty(thirdpartyId)) {
            throw BusinessException.error("选择的音色训练未完成，无法使用");
        }*/
        return voice;
    }

    /**
     * 当前用户是否可使用该音色：本人私有音色，或平台公共音色（user_id=0, is_public=1）。
     */
    private boolean isVoiceAccessible(AssetVoice voice, Long userId) {
        if (voice == null || Objects.equals(voice.getIsTmp(), 1)) {
            return false;
        }
        return Objects.equals(voice.getUserId(), userId)
                || (voice.getIsPublic() != null && voice.getIsPublic() == 1);
    }
}