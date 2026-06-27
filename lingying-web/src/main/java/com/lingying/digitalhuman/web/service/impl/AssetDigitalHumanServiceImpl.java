package com.lingying.digitalhuman.web.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lingying.digitalhuman.common.constants.DigitalHumanGenTypeConstants;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.common.enums.AiModelTypeEnum;
import com.lingying.digitalhuman.common.enums.AiProviderCodeEnum;
import com.lingying.digitalhuman.common.enums.DigitalHumanProviderCodeEnum;
import com.lingying.digitalhuman.common.enums.DigitalHumanStatus;
import com.lingying.digitalhuman.common.enums.TmpFeatureCodeEnum;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.taskqueue.TaskQueueService;
import com.lingying.digitalhuman.taskqueue.TaskQueueTypes;
import com.lingying.digitalhuman.core.dto.*;
import com.lingying.digitalhuman.core.entity.AssetDhVoiceRelation;
import com.lingying.digitalhuman.core.entity.AssetDigitalHuman;
import com.lingying.digitalhuman.core.mapstruct.DigitalHumanConvert;
import com.lingying.digitalhuman.core.mq.MqProducer;
import com.lingying.digitalhuman.core.mq.msg.DhUsageMessage;
import com.lingying.digitalhuman.core.mq.msg.DigitalHumanImgGenPayload;
import com.lingying.digitalhuman.core.mq.msg.DigitalHumanTextGenPayload;
import com.lingying.digitalhuman.core.mq.msg.DigitalHumanVideoGenPayload;
import com.lingying.digitalhuman.core.json.FailReasonCodec;
import com.lingying.digitalhuman.core.vo.AssetDigitalHumanTaskStatusVo;
import com.lingying.digitalhuman.core.vo.AssetDigitalHumanVo;
import com.lingying.digitalhuman.integration.aliyun.OssService;
import com.lingying.digitalhuman.integration.utils.OSSUtil;
import com.lingying.digitalhuman.integration.utils.ReferenceImageDimensionValidator;
import com.lingying.digitalhuman.web.mapper.AssetDigitalHumanMapper;
import com.lingying.digitalhuman.web.service.IAssetDhImgService;
import com.lingying.digitalhuman.web.service.IAssetDhVoiceRelationService;
import com.lingying.digitalhuman.web.service.IAssetDigitalHumanService;
import com.lingying.digitalhuman.web.service.IAiModelService;
import com.lingying.digitalhuman.web.service.IAssetImgService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.lingying.digitalhuman.web.utils.SecurityUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * <p>
 * 数字人形象表 服务实现类
 * </p>
 *
 * @author codegen
 * @since 2026-05-11
 */
@Slf4j
@Service
public class AssetDigitalHumanServiceImpl extends ServiceImpl<AssetDigitalHumanMapper, AssetDigitalHuman> implements IAssetDigitalHumanService {

    @Resource
    MqProducer mqProducer;
    @Resource
    OssService ossService;
    @Resource
    IAiModelService aiModelService;
    @Resource
    DigitalHumanConvert convert;
    @Resource
    IAssetDhVoiceRelationService dhVoiceRelationService;
    @Resource
    IAssetDhImgService assetDhImgService;
    @Resource
    IAssetImgService assetImgService;
    @Resource
    TaskQueueService taskQueueService;

    @Transactional(rollbackFor = Exception.class)
    @Override
    public String videoGenDH(VideoGenDHDto info) {
        Long userId = SecurityUtils.getUserId();
        AssetDigitalHuman entity = convert.toEntity(info);
        entity.setName(StrUtil.trim(entity.getName()));
        assertDigitalHumanNameAvailable(userId, entity.getName(), null);
        entity.setGenType(DigitalHumanGenTypeConstants.VIDEO_GEN);
        entity.setStatus(0);
        entity.setDhProviderCode(DigitalHumanProviderCodeEnum.defaultProvider().getCode());
        entity.setCoverUrl(OSSUtil.getSimpleCover(info.getTrainingVideoUrl()));
        entity.setIsPublic(0);
        this.save(entity);
        Long id = entity.getId();
        taskQueueService.preDeductAndRecord(userId, TaskQueueTypes.VIDEO_GEN_DH, id, 1,
                TmpFeatureCodeEnum.VIDEO_GEN_DH_CODE);
        String taskId = String.valueOf(id);
        DigitalHumanVideoGenPayload payload = new DigitalHumanVideoGenPayload();
        payload.setDigitalHumanId(id);
        payload.setUserId(SecurityUtils.getUserId());
        payload.setSseId(SecurityUtils.getSseId());
        payload.setTaskId(taskId);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    mqProducer.send(MqTopicConstants.VIDEO_GEN_DH_TASK, JSON.toJSONString(payload));
                    log.info(">>>> 已提交视频生数字人任务, digitalHumanId={}", id);
                } catch (Exception ex) {
                    log.error("事务已提交但投递视频生数字人 MQ 失败, digitalHumanId={}", id, ex);
                }
            }
        });
        return taskId;
    }

    @Override
    public Page<AssetDigitalHumanVo> dhList(DigitalHumanQueryDto query) {
        query.setUserId(SecurityUtils.getUserId());
        Page<AssetDigitalHumanVo> page = this.baseMapper.dhList(query.toPage(), query);
        if (page == null || CollUtil.isEmpty(page.getRecords())) {
            return page;
        }
        page.getRecords().forEach(vo -> {
            String userReason = FailReasonCodec.resolveUserReason(vo.getErrorMsg());
            vo.setUserErrorMsg(userReason);
            // 兼容前端旧字段读取：errorMsg 直接回传用户可读文案
            vo.setErrorMsg(userReason);
        });
        return page;
    }

    @Override
    public List<AssetDigitalHumanVo> listByVoiceId(Long voiceId) {
        return this.baseMapper.listByVoiceId(voiceId, SecurityUtils.getUserId());
    }

    @Override
    public void unbindVoice(Long voiceId, Long digitalHumanId) {
        if (voiceId == null || digitalHumanId == null) {
            throw BusinessException.error("音色和数字人ID不能为空");
        }
        AssetDigitalHumanVo digitalHuman = this.getVoById(digitalHumanId, SecurityUtils.getUserId());
        if (digitalHuman == null) {
            throw BusinessException.error("数字人不存在或无权使用");
        }
        if (ObjUtil.notEqual(digitalHuman.getVoiceId(), voiceId)) {
            throw BusinessException.error("数字人和音色不存在绑定关系");
        }

        dhVoiceRelationService.unbindVoice(List.of(digitalHumanId), voiceId, SecurityUtils.getUserId());
    }

    private AssetDigitalHumanVo getVoById(Long digitalHumanId, Long userId) {
        return this.baseMapper.getVoById(digitalHumanId, userId);
    }

    @Transactional(rollbackFor = Exception.class)
    @Override
    public void bindVoice(Long voiceId, Set<Long> digitalHumanIds) {
        if (voiceId == null) {
            throw BusinessException.error("音色ID不能为null");
        }

        Set<Long> targetHumanIdSet = Optional.ofNullable(digitalHumanIds).orElse(new HashSet<>());
        if (CollUtil.isEmpty(targetHumanIdSet)) {
            return; // 目标为空，无需绑定直接返回
        }

        // 1. 获取库中现有的绑定关系
        List<AssetDigitalHumanVo> oldBindList = listByVoiceId(voiceId);

        Set<Long> oldBindHumanIdSet = CollUtil.isEmpty(oldBindList) ?
                new HashSet<>() :
                oldBindList.stream().map(AssetDigitalHumanVo::getId).collect(Collectors.toSet());

        // 2. 过滤出真正需要【新增绑定】的 ID (排除掉已经绑定的)
        List<Long> newBindIds = targetHumanIdSet.stream()
                .filter(id -> !oldBindHumanIdSet.contains(id))
                .collect(Collectors.toList());

        if (CollUtil.isEmpty(newBindIds)) {
            return; // 请求的数字人都已经绑定了该音色，无需重复操作
        }

        // 3. 校验数量：原先已绑定的数量 + 本次新增的数量 不能超过5个
        if (oldBindHumanIdSet.size() + newBindIds.size() > 5) {
            throw BusinessException.error("音色最多只能绑定5个数字人");
        }

        // 4. 校验需要新增绑定的数字人状态
        long count = this.count(new LambdaQueryWrapper<AssetDigitalHuman>()
                .and(w -> w.eq(AssetDigitalHuman::getUserId, SecurityUtils.getUserId())
                        .or()
                        .ne(AssetDigitalHuman::getIsPublic, 0))
                .eq(AssetDigitalHuman::getStatus, 1)
                .in(AssetDigitalHuman::getId, newBindIds)
        );

        if (count != newBindIds.size()) {
            throw BusinessException.error("当前操作数字人存在不可用数字人，请刷新页面后重试");
        }

        // 5. 执行新增绑定
        dhVoiceRelationService.bindVoice(newBindIds, voiceId, SecurityUtils.getUserId());
    }

    @Transactional(rollbackFor = Exception.class) // 添加事务支持级联删除
    @Override
    public void deleteDH(DigitalHumanDeleteDto info) {
        Long id = info.getId();

        AssetDigitalHuman digitalHuman = this.getById(id);
        // 【修复】这里之前错误地使用了 digitalHuman.getStatus() 去对比 userId
        if (digitalHuman == null || ObjUtil.notEqual(digitalHuman.getUserId(), SecurityUtils.getUserId())) {
            throw BusinessException.error("删除失败，数字人不存在或无权操作");
        }
        this.removeById(id);

        dhVoiceRelationService.removeByDhId(id);
    }

    @Override
    public void editDH(DigitalHumanUpdateDto info) {
        Long id = info.getId();
        String name = info.getName() == null ? null : info.getName().trim();
        Long userId = SecurityUtils.getUserId();
        AssetDigitalHuman digitalHuman = this.getById(id);
        if (digitalHuman == null || ObjUtil.notEqual(digitalHuman.getUserId(), userId)) {
            throw BusinessException.error("数字人不存在或无权操作");
        }
        if (!ObjUtil.equal(name, digitalHuman.getName())) {
            assertDigitalHumanNameAvailable(userId, name, id);
        }
        boolean updated = this.update(new LambdaUpdateWrapper<AssetDigitalHuman>()
                .eq(AssetDigitalHuman::getId, id)
                .eq(AssetDigitalHuman::getName, digitalHuman.getName())
                .set(AssetDigitalHuman::getName, name));
        if (!updated) {
            throw BusinessException.error("存在并行操作，请刷新页面后重试");
        }
    }

    private void assertDigitalHumanNameAvailable(Long userId, String name, Long excludeId) {
        if (StrUtil.isBlank(name)) {
            return;
        }
        LambdaQueryWrapper<AssetDigitalHuman> wrapper = new LambdaQueryWrapper<AssetDigitalHuman>()
                .eq(AssetDigitalHuman::getUserId, userId)
                .eq(AssetDigitalHuman::getName, name);
        if (excludeId != null) {
            wrapper.ne(AssetDigitalHuman::getId, excludeId);
        }
        if (this.count(wrapper) > 0) {
            throw BusinessException.error("数字人名称已存在，请更换名称");
        }
    }

    @Override
    public AssetDigitalHuman checkDigitalHuman(Long id) {
        AssetDigitalHuman digitalHuman = this.getById(id);
        if (digitalHuman == null || (ObjUtil.notEqual(digitalHuman.getUserId(), SecurityUtils.getUserId()) && digitalHuman.getIsPublic() == 0)) {
            throw BusinessException.error("数字人不存在或无权使用");
        }
        DigitalHumanStatus status = DigitalHumanStatus.fromCode(digitalHuman.getStatus());
        if (status == DigitalHumanStatus.PROCESSING) {
            throw BusinessException.error("选择的数字人还在生成中，无法使用");
        } else if (status == DigitalHumanStatus.FAILURE) {
            throw BusinessException.error("选择的数字人生成失败，无法使用");
        } else if (status == DigitalHumanStatus.AUTH_FAILURE) {
            throw BusinessException.error("选择的数字人授权失败，无法使用");
        }
        String thirdpartyId = digitalHuman.getThirdpartyId();
        if (StrUtil.isEmpty(thirdpartyId)) {
            throw BusinessException.error("选择的数字人未生成完成，无法使用");
        }
        return digitalHuman;
    }

    @Override
    public void addUse(Long digitalHumanId, Long userId) {
        DhUsageMessage message = new DhUsageMessage();
        message.setUserId(userId);
        message.setDigitalHumanId(digitalHumanId);
        message.setTimestamp(LocalDateTime.now());
        mqProducer.send(MqTopicConstants.DH_USAGE_TOPIC, JSON.toJSONString(message));
    }

    @Override
    public List<AssetDigitalHumanVo> recommendDH(Long userId) {
        return baseMapper.recommendDh(userId);
    }

    @Transactional(rollbackFor = Exception.class)
    @Override
    public Long textGenDH(TextGenDHDto info) {
        Long userId = SecurityUtils.getUserId();
        String videoModelCode = aiModelService.requireModelCode(info.getVideoModelId(), AiModelTypeEnum.VIDEO);
        String aiProviderCode = aiModelService.requireProviderCode(info.getVideoModelId(), AiModelTypeEnum.VIDEO);
        String humanImg = info.getHumanImg().trim();
        ReferenceImageDimensionValidator.validateUrl(humanImg, "AI人像图片");

        AssetDigitalHuman entity = new AssetDigitalHuman();
        entity.setName(info.getName().trim());
        assertDigitalHumanNameAvailable(userId, entity.getName(), null);
        entity.setCoverUrl(humanImg);
        entity.setGenType(DigitalHumanGenTypeConstants.TEXT_GEN);
        entity.setStatus(0);
        entity.setAiProviderCode(aiProviderCode);
        entity.setDhProviderCode(DigitalHumanProviderCodeEnum.defaultProvider().getCode());
        entity.setVoiceClone(0);
        entity.setIsPublic(0);
        entity.setVideoModelId(info.getVideoModelId());
        if (StrUtil.isNotBlank(info.getVideoPrompt())) {
            entity.setVideoPrompt(info.getVideoPrompt().trim());
        }
        if (StrUtil.isNotBlank(info.getVideoSpokenScript())) {
            entity.setVideoSpokenScript(info.getVideoSpokenScript().trim());
        }
        this.save(entity);

        Long digitalHumanId = entity.getId();
        taskQueueService.preDeductAndRecord(userId, TaskQueueTypes.TEXT_GEN_DH, digitalHumanId, 1,
                TmpFeatureCodeEnum.TEXT_GEN_DH_CODE);
        assetDhImgService.replaceImagesForDh(digitalHumanId, humanImg, List.of());
        String taskId = String.valueOf(digitalHumanId);

        DigitalHumanTextGenPayload payload = new DigitalHumanTextGenPayload();
        payload.setDigitalHumanId(digitalHumanId);
        payload.setUserId(userId);
        payload.setTaskId(taskId);
        payload.setSseId(SecurityUtils.getSseId());
        payload.setHumanImgUrl(humanImg);
        payload.setVideoModelId(info.getVideoModelId());
        payload.setVideoModelCode(videoModelCode);
        payload.setAiProviderCode(aiProviderCode);
        payload.setDhProviderCode(entity.getDhProviderCode());
        if (StrUtil.isNotBlank(info.getVideoPrompt())) {
            payload.setVideoPrompt(info.getVideoPrompt().trim());
        }
        if (StrUtil.isNotBlank(info.getVideoSpokenScript())) {
            payload.setVideoSpokenScript(info.getVideoSpokenScript().trim());
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    mqProducer.send(MqTopicConstants.TEXT_GEN_DH_TASK, JSON.toJSONString(payload));
                    log.info(">>>> 已提交文字生数字人任务, digitalHumanId={}", digitalHumanId);
                } catch (Exception ex) {
                    log.error("事务已提交但投递文字生数字人 MQ 失败, digitalHumanId={}", digitalHumanId, ex);
                }
            }
        });

        return digitalHumanId;
    }

    @Transactional(rollbackFor = Exception.class)
    @Override
    public Long imgGenDH(ImgGenDHDto info) {
        Long userId = SecurityUtils.getUserId();
        Long digitalHumanId = prepareImgGenDigitalHumanForSales(info);
        AssetDigitalHuman entity = this.getById(digitalHumanId);
        String videoModelCode = aiModelService.requireModelCode(info.getVideoModelId(), AiModelTypeEnum.VIDEO);
        String aiProviderCode = aiModelService.requireProviderCode(info.getVideoModelId(), AiModelTypeEnum.VIDEO);
        String frontalPhoto = info.getFrontalPhoto().trim();
        List<String> otherPhotos = collectOtherPhotos(info.getOtherPhotos(), frontalPhoto);
        String taskId = String.valueOf(digitalHumanId);

        DigitalHumanImgGenPayload payload = new DigitalHumanImgGenPayload();
        payload.setDigitalHumanId(digitalHumanId);
        payload.setUserId(userId);
        payload.setTaskId(taskId);
        payload.setSseId(SecurityUtils.getSseId());
        payload.setFrontalPhotoUrl(frontalPhoto);
        payload.setOtherPhotoUrls(otherPhotos);
        payload.setVideoModelId(info.getVideoModelId());
        payload.setVideoModelCode(videoModelCode);
        payload.setAiProviderCode(aiProviderCode);
        payload.setDhProviderCode(entity.getDhProviderCode());
        if (StrUtil.isNotBlank(info.getLicencesVideo())) {
            payload.setLicencesVideoUrl(info.getLicencesVideo().trim());
        }
        if (StrUtil.isNotBlank(info.getVideoPrompt())) {
            payload.setVideoPrompt(info.getVideoPrompt().trim());
        }
        if (StrUtil.isNotBlank(info.getVideoSpokenScript())) {
            payload.setVideoSpokenScript(info.getVideoSpokenScript().trim());
        }

        taskQueueService.preDeductAndRecord(userId, TaskQueueTypes.IMG_GEN_DH, digitalHumanId, 1,
                TmpFeatureCodeEnum.IMG_GEN_DH_CODE);

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    mqProducer.send(MqTopicConstants.IMG_GEN_DH_TASK, JSON.toJSONString(payload));
                    log.info(">>>> 已提交图生数字人任务, digitalHumanId={}, photoCount={}",
                            digitalHumanId, 1 + otherPhotos.size());
                } catch (Exception ex) {
                    log.error("事务已提交但投递图生数字人 MQ 失败, digitalHumanId={}", digitalHumanId, ex);
                }
            }
        });

        return digitalHumanId;
    }

    @Override
    public String optimizeImage(OptimizeImageDto info) {
        return assetImgService.submitOptimizeImage(info);
    }

    @Transactional(rollbackFor = Exception.class)
    @Override
    public Long prepareImgGenDigitalHumanForSales(ImgGenDHDto info) {
        Long userId = SecurityUtils.getUserId();
        String frontalPhoto = info.getFrontalPhoto().trim();
        List<String> otherPhotos = collectOtherPhotos(info.getOtherPhotos(), frontalPhoto);
        ReferenceImageDimensionValidator.validateUrl(frontalPhoto, "正脸照片");
        for (int i = 0; i < otherPhotos.size(); i++) {
            ReferenceImageDimensionValidator.validateUrl(otherPhotos.get(i), "其他角度照片" + (i + 1));
        }
        aiModelService.requireModelCode(info.getVideoModelId(), AiModelTypeEnum.VIDEO);
        String aiProviderCode = aiModelService.requireProviderCode(info.getVideoModelId(), AiModelTypeEnum.VIDEO);

        AssetDigitalHuman entity = new AssetDigitalHuman();
        entity.setName(info.getName().trim());
        assertDigitalHumanNameAvailable(userId, entity.getName(), null);
        entity.setCoverUrl(frontalPhoto);
        entity.setGenType(DigitalHumanGenTypeConstants.IMAGE_GEN);
        entity.setStatus(0);
        entity.setAiProviderCode(aiProviderCode);
        entity.setDhProviderCode(DigitalHumanProviderCodeEnum.defaultProvider().getCode());
        entity.setVoiceClone(0);
        entity.setIsPublic(0);
        entity.setVideoModelId(info.getVideoModelId());
        if (StrUtil.isNotBlank(info.getVideoPrompt())) {
            entity.setVideoPrompt(info.getVideoPrompt().trim());
        }
        if (StrUtil.isNotBlank(info.getVideoSpokenScript())) {
            entity.setVideoSpokenScript(info.getVideoSpokenScript().trim());
        }
        this.save(entity);

        Long digitalHumanId = entity.getId();
        assetDhImgService.replaceImagesForDh(digitalHumanId, frontalPhoto, otherPhotos);
        return digitalHumanId;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String retry(DigitalHumanRetryDto info) {
        if (info == null || info.getDigitalHumanId() == null) {
            throw BusinessException.error("digitalHumanId 不能为空");
        }
        Long userId = SecurityUtils.getUserId();
        Long digitalHumanId = info.getDigitalHumanId();

        AssetDigitalHuman dh = this.getById(digitalHumanId);
        if (dh == null || (ObjUtil.notEqual(dh.getUserId(), userId) && ObjUtil.equal(dh.getIsPublic(), 0))) {
            throw BusinessException.error("数字人不存在或无权操作");
        }
        DigitalHumanStatus status = DigitalHumanStatus.fromCode(ObjUtil.defaultIfNull(dh.getStatus(), 0));
        if (status == DigitalHumanStatus.SUCCESS) {
            throw BusinessException.error("数字人已生成成功，无需重试");
        }
        if (status == DigitalHumanStatus.PROCESSING) {
            throw BusinessException.error("数字人正在生成中，无需重试");
        }
        // 仅允许 FAILURE/AUTH_FAILURE 重试
        if (status != DigitalHumanStatus.FAILURE && status != DigitalHumanStatus.AUTH_FAILURE) {
            throw BusinessException.error("数字人状态不支持重试");
        }

        String mode = StrUtil.blankToDefault(info.getMode(), "restart");
        boolean restart = "restart".equalsIgnoreCase(mode);
        if (!restart && !"resume".equalsIgnoreCase(mode)) {
            throw BusinessException.error("不支持的 mode：" + mode);
        }

        Integer genType = dh.getGenType();
        boolean textOrImgGen = ObjUtil.equal(genType, DigitalHumanGenTypeConstants.TEXT_GEN)
                || ObjUtil.equal(genType, DigitalHumanGenTypeConstants.IMAGE_GEN);
        // 文生/图生失败重试：火山临时视频约 1–2 天过期，必须重新图生视频，不能续 poll 旧 taskCode
        boolean clearVolcTaskCode = restart || textOrImgGen;
        boolean clearThirdpartyId = restart;
        boolean clearTrainingVideo = restart;
        if (textOrImgGen && !restart
                && StrUtil.isNotBlank(dh.getTrainingVideoUrl())
                && !ossService.isOwnBucketUrl(dh.getTrainingVideoUrl())) {
            clearTrainingVideo = true;
        }

        boolean updated = this.update(new LambdaUpdateWrapper<AssetDigitalHuman>()
                .eq(AssetDigitalHuman::getId, digitalHumanId)
                .eq(AssetDigitalHuman::getUserId, dh.getUserId())
                .set(AssetDigitalHuman::getStatus, DigitalHumanStatus.PROCESSING.getCode())
                .set(AssetDigitalHuman::getErrorMsg, null)
                .set(clearThirdpartyId, AssetDigitalHuman::getThirdpartyId, null)
                .set(clearVolcTaskCode, AssetDigitalHuman::getThirdpartyVideoTaskCode, null)
                .set(clearTrainingVideo, AssetDigitalHuman::getTrainingVideoUrl, null)
        );
        if (!updated) {
            throw BusinessException.error("重试失败：数字人状态已变更，请刷新后重试");
        }

        String taskId = String.valueOf(digitalHumanId);
        String sseId = SecurityUtils.getSseId();
        String mqTopic;
        String mqPayload;

        if (ObjUtil.equal(genType, DigitalHumanGenTypeConstants.VIDEO_GEN)) {
            DigitalHumanVideoGenPayload payload = new DigitalHumanVideoGenPayload();
            payload.setDigitalHumanId(digitalHumanId);
            payload.setUserId(userId);
            payload.setSseId(sseId);
            payload.setTaskId(taskId);
            mqTopic = MqTopicConstants.VIDEO_GEN_DH_TASK;
            mqPayload = JSON.toJSONString(payload);
        } else if (ObjUtil.equal(genType, DigitalHumanGenTypeConstants.TEXT_GEN)) {
            DigitalHumanTextGenPayload payload = new DigitalHumanTextGenPayload();
            payload.setDigitalHumanId(digitalHumanId);
            payload.setUserId(userId);
            payload.setSseId(sseId);
            payload.setTaskId(taskId);
            mqTopic = MqTopicConstants.TEXT_GEN_DH_TASK;
            mqPayload = JSON.toJSONString(payload);
        } else if (ObjUtil.equal(genType, DigitalHumanGenTypeConstants.IMAGE_GEN)) {
            DigitalHumanImgGenPayload payload = new DigitalHumanImgGenPayload();
            payload.setDigitalHumanId(digitalHumanId);
            payload.setUserId(userId);
            payload.setSseId(sseId);
            payload.setTaskId(taskId);
            mqTopic = MqTopicConstants.IMG_GEN_DH_TASK;
            mqPayload = JSON.toJSONString(payload);
        } else {
            throw BusinessException.error("未知的数字人生成类型，无法重试");
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    mqProducer.send(mqTopic, mqPayload);
                    log.info(">>>> 数字人重试已投递 MQ, digitalHumanId={}, topic={}", digitalHumanId, mqTopic);
                } catch (Exception ex) {
                    log.error("事务已提交但投递数字人重试 MQ 失败, digitalHumanId={}, topic={}",
                            digitalHumanId, mqTopic, ex);
                }
            }
        });

        return taskId;
    }

    @Override
    public List<AssetDigitalHumanTaskStatusVo> listTaskStatus(TaskStatusBatchQueryDto query) {
        if (query == null || CollUtil.isEmpty(query.getIds())) {
            return List.of();
        }
        List<Long> ids = query.getIds().stream()
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        if (CollUtil.isEmpty(ids)) {
            return List.of();
        }
        Long userId = SecurityUtils.getUserId();
        List<AssetDigitalHuman> list = this.list(new LambdaQueryWrapper<AssetDigitalHuman>()
                .in(AssetDigitalHuman::getId, ids)
                .eq(AssetDigitalHuman::getUserId, userId));
        return list.stream().map(this::toTaskStatusVo).collect(Collectors.toList());
    }

    private AssetDigitalHumanTaskStatusVo toTaskStatusVo(AssetDigitalHuman entity) {
        AssetDigitalHumanTaskStatusVo vo = new AssetDigitalHumanTaskStatusVo();
        vo.setId(entity.getId());
        vo.setStatus(entity.getStatus());
        vo.setCoverUrl(entity.getCoverUrl());
        vo.setTrainingVideoUrl(entity.getTrainingVideoUrl());
        if (entity.getStatus() != null
                && (Objects.equals(entity.getStatus(), DigitalHumanStatus.FAILURE.getCode())
                || Objects.equals(entity.getStatus(), DigitalHumanStatus.AUTH_FAILURE.getCode()))) {
            vo.setErrorMsg(FailReasonCodec.resolveUserReason(entity.getErrorMsg()));
        }
        return vo;
    }

    private List<String> collectOtherPhotos(List<String> otherPhotos, String frontalPhoto) {
        if (CollUtil.isEmpty(otherPhotos)) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (String photo : otherPhotos) {
            if (StrUtil.isBlank(photo)) {
                continue;
            }
            String trimmed = photo.trim();
            if (trimmed.equals(frontalPhoto) || result.contains(trimmed)) {
                continue;
            }
            result.add(trimmed);
        }
        return result;
    }
}