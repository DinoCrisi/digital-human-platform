package com.lingying.digitalhuman.web.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.common.enums.AssetImgTaskTypeEnum;
import com.lingying.digitalhuman.common.enums.AiModelTypeEnum;
import com.lingying.digitalhuman.common.enums.ImageAspectRatioEnum;
import com.lingying.digitalhuman.common.enums.ImageOptimizeQualityEnum;
import com.lingying.digitalhuman.common.enums.ImageOptimizeResponseFormatEnum;
import com.lingying.digitalhuman.common.enums.ImageOptimizeSizeEnum;
import com.lingying.digitalhuman.common.enums.PromptDictTypeEnum;
import com.lingying.digitalhuman.common.enums.TmpFeatureCodeEnum;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.taskqueue.TaskQueueService;
import com.lingying.digitalhuman.taskqueue.TaskQueueTypes;
import com.lingying.digitalhuman.core.dto.OptimizeImageDto;
import com.lingying.digitalhuman.core.dto.TextGenImageDto;
import com.lingying.digitalhuman.core.entity.AssetImg;
import com.lingying.digitalhuman.core.mq.MqProducer;
import com.lingying.digitalhuman.core.mq.msg.TextGenImageTaskPayload;
import com.lingying.digitalhuman.core.vo.AssetImgTaskVo;
import com.lingying.digitalhuman.integration.volcengine.config.GptImageProperties;
import com.lingying.digitalhuman.integration.volcengine.support.GptImageSourceUrlValidator;
import com.lingying.digitalhuman.web.mapper.AssetImgMapper;
import com.lingying.digitalhuman.web.service.IAiModelService;
import com.lingying.digitalhuman.web.service.IAssetImgService;
import com.lingying.digitalhuman.web.service.IPromptDictService;
import com.lingying.digitalhuman.web.utils.SecurityUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.List;

/**
 * 图片生成任务表 服务实现类
 */
@Slf4j
@Service
public class AssetImgServiceImpl extends ServiceImpl<AssetImgMapper, AssetImg> implements IAssetImgService {

    private static final int STATUS_GENERATING = 0;
    private static final int STATUS_FAILED = 2;

    @Resource
    MqProducer mqProducer;
    @Resource
    IAiModelService aiModelService;
    @Resource
    IPromptDictService promptDictService;
    @Resource
    TaskQueueService taskQueueService;
    @Resource
    GptImageProperties gptImageProperties;
    @Resource
    GptImageSourceUrlValidator gptImageSourceUrlValidator;

    @Transactional(rollbackFor = Exception.class)
    @Override
    public String submitTextGenImage(TextGenImageDto info) {
        List<Long> styleIds = info.getImageStyleIds();
        String primaryStyle = promptDictService.requirePromptValue(
                styleIds.get(0), PromptDictTypeEnum.IMAGE_STYLE);
        List<String> secondaryStyles = new ArrayList<>();
        for (int i = 1; i < styleIds.size(); i++) {
            secondaryStyles.add(promptDictService.requirePromptValue(
                    styleIds.get(i), PromptDictTypeEnum.IMAGE_STYLE));
        }
        String prompt = buildImagePrompt(info.getText().trim(), primaryStyle, secondaryStyles);
        Long userId = SecurityUtils.getUserId();
        String modelCode = aiModelService.requireModelCode(info.getAiModelId(), AiModelTypeEnum.IMAGE);
        String aiProviderCode = aiModelService.requireProviderCode(info.getAiModelId(), AiModelTypeEnum.IMAGE);
        String aspectRatio = ImageAspectRatioEnum.fromCode(info.getAspectRatio()).getCode();

        AssetImg task = new AssetImg();
        task.setStatus(STATUS_GENERATING);
        task.setAiProviderCode(aiProviderCode);
        task.setTaskType(AssetImgTaskTypeEnum.TEXT_GEN.getCode());
        this.save(task);
        Long imgTaskId = task.getId();

        taskQueueService.preDeductAndRecord(userId, TaskQueueTypes.TEXT_GEN_IMAGE, imgTaskId, 1,
                TmpFeatureCodeEnum.TEXT_GEN_IMAGE_CODE);

        TextGenImageTaskPayload payload = new TextGenImageTaskPayload();
        payload.setImgTaskId(imgTaskId);
        payload.setSseId(SecurityUtils.getSseId());
        payload.setUserId(userId);
        payload.setPrompt(prompt);
        payload.setModelCode(modelCode);
        payload.setAiProviderCode(aiProviderCode);
        payload.setAspectRatio(aspectRatio);
        payload.setTaskType(AssetImgTaskTypeEnum.TEXT_GEN.getCode());

        log.info(">>>> 用户 {} 提交文生图任务, imgTaskId={}, aiModelId={}, modelCode={}, provider={}, aspectRatio={}, imageStyleIds={}",
                userId, imgTaskId, info.getAiModelId(), modelCode, aiProviderCode, aspectRatio, styleIds);

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    mqProducer.send(MqTopicConstants.TEXT_GEN_IMAGE_TASK, JSON.toJSONString(payload));
                    log.info(">>>> 文生图任务已投递 MQ, imgTaskId={}", imgTaskId);
                } catch (Exception ex) {
                    log.error("事务已提交但投递文生图 MQ 失败, imgTaskId={}", imgTaskId, ex);
                    handleMqPublishFailure(imgTaskId, TaskQueueTypes.TEXT_GEN_IMAGE);
                }
            }
        });

        return String.valueOf(imgTaskId);
    }

    @Transactional(rollbackFor = Exception.class)
    @Override
    public String submitOptimizeImage(OptimizeImageDto info) {
        // 复用 t_asset_img 与既有 MQ topic/consumer：前端可继续用 common/imageTask 轮询兜底，减少链路分叉带来的维护成本。
        if (!Boolean.TRUE.equals(gptImageProperties.getEnabled())) {
            throw BusinessException.error("图片优化能力未开启");
        }
        if (StrUtil.isBlank(gptImageProperties.getApiKey())) {
            throw BusinessException.error("图片优化服务未配置，请联系管理员");
        }
        String sourceImgUrl = info.getSourceImgUrl().trim();
        String optimizePrompt = StrUtil.blankToDefault(
                info.getOptimizePrompt(), gptImageProperties.getDefaultOptimizePrompt());
        assertAllowedSourceUrl(sourceImgUrl);

        String size = ImageOptimizeSizeEnum.normalize(
                StrUtil.blankToDefault(info.getSize(), gptImageProperties.getDefaultSize()));
        String quality = ImageOptimizeQualityEnum.normalize(
                StrUtil.blankToDefault(info.getQuality(), gptImageProperties.getDefaultQuality()));
        String responseFormat = ImageOptimizeResponseFormatEnum.normalize(
                StrUtil.blankToDefault(info.getResponseFormat(), gptImageProperties.getDefaultResponseFormat()));

        Long userId = SecurityUtils.getUserId();
        AssetImg task = new AssetImg();
        task.setStatus(STATUS_GENERATING);
        task.setTaskType(AssetImgTaskTypeEnum.IMG_OPTIMIZE.getCode());
        task.setSourceImgUrl(sourceImgUrl);
        this.save(task);
        Long imgTaskId = task.getId();

        taskQueueService.preDeductAndRecord(userId, TaskQueueTypes.IMG_OPTIMIZE, imgTaskId, 1,
                TmpFeatureCodeEnum.IMG_OPTIMIZE_CODE);

        TextGenImageTaskPayload payload = new TextGenImageTaskPayload();
        payload.setImgTaskId(imgTaskId);
        payload.setSseId(SecurityUtils.getSseId());
        payload.setUserId(userId);
        payload.setTaskType(AssetImgTaskTypeEnum.IMG_OPTIMIZE.getCode());
        payload.setSourceImgUrl(sourceImgUrl);
        payload.setOptimizePrompt(optimizePrompt);
        payload.setSize(size);
        payload.setQuality(quality);
        payload.setResponseFormat(responseFormat);

        log.info(">>>> 用户 {} 提交图片优化任务, imgTaskId={}, sourceImgUrl={}, size={}, quality={}, responseFormat={}",
                userId, imgTaskId, abbreviateUrlForLog(sourceImgUrl), size, quality, responseFormat);

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    mqProducer.send(MqTopicConstants.TEXT_GEN_IMAGE_TASK, JSON.toJSONString(payload));
                    log.info(">>>> 图片优化任务已投递 MQ, imgTaskId={}", imgTaskId);
                } catch (Exception ex) {
                    log.error("事务已提交但投递图片优化 MQ 失败, imgTaskId={}", imgTaskId, ex);
                    handleMqPublishFailure(imgTaskId, TaskQueueTypes.IMG_OPTIMIZE);
                }
            }
        });
        return String.valueOf(imgTaskId);
    }

    @Override
    public AssetImgTaskVo getImageTask(Long taskId) {
        AssetImg task = this.getById(taskId);
        if (task == null || ObjUtil.equals(task.getIsDeleted(), 1)) {
            throw BusinessException.error("图片任务不存在或已删除");
        }
        Long userId = SecurityUtils.getUserId();
        taskQueueService.assertTaskOwnerIfRecorded(userId, resolveTaskQueueType(task), taskId);
        AssetImgTaskVo vo = new AssetImgTaskVo();
        vo.setId(task.getId());
        vo.setImgUrl(task.getImgUrl());
        vo.setStatus(task.getStatus());
        vo.setCreatedAt(task.getCreatedAt());
        vo.setErrorMsg(task.getErrorMsg());
        return vo;
    }

    private void assertAllowedSourceUrl(String sourceImgUrl) {
        gptImageSourceUrlValidator.assertAllowedSourceUrl(sourceImgUrl);
    }

    private void handleMqPublishFailure(Long imgTaskId, String taskQueueType) {
        boolean updated = this.update(new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<AssetImg>()
                .eq(AssetImg::getId, imgTaskId)
                .eq(AssetImg::getStatus, STATUS_GENERATING)
                .set(AssetImg::getStatus, STATUS_FAILED)
                .set(AssetImg::getErrorMsg, "任务投递失败，请重试"));
        if (updated) {
            taskQueueService.settle(taskQueueType, imgTaskId, false);
        }
    }

    private String resolveTaskQueueType(AssetImg task) {
        AssetImgTaskTypeEnum taskType = AssetImgTaskTypeEnum.fromCode(task.getTaskType());
        return taskType == AssetImgTaskTypeEnum.IMG_OPTIMIZE
                ? TaskQueueTypes.IMG_OPTIMIZE
                : TaskQueueTypes.TEXT_GEN_IMAGE;
    }

    private static String abbreviateUrlForLog(String url) {
        if (StrUtil.isBlank(url)) {
            return "";
        }
        int queryIdx = url.indexOf('?');
        return queryIdx > 0 ? url.substring(0, queryIdx) + "?..." : url;
    }

    private String buildImagePrompt(String description, String primaryStyle, List<String> secondaryStyles) {
        StringBuilder sb = new StringBuilder(description).append("，");
        if (CollUtil.isEmpty(secondaryStyles)) {
            sb.append(primaryStyle);
        } else {
            sb.append("以").append(primaryStyle).append("为主风格，融合")
                    .append(String.join("、", secondaryStyles));
        }
        sb.append("，高清，主体清晰，适合作为数字人形象照");
        return sb.toString();
    }
}
