package com.lingying.digitalhuman.schedule.consumer.image;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.lingying.digitalhuman.common.enums.AssetImgTaskTypeEnum;
import com.lingying.digitalhuman.common.util.AssetImgTaskTypeResolver;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.common.trace.BizStep;
import com.lingying.digitalhuman.common.trace.BizTraceContext;
import com.lingying.digitalhuman.schedule.util.ScheduleLogUtils;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.core.entity.AssetImg;
import com.lingying.digitalhuman.core.json.FailReasonDomain;
import com.lingying.digitalhuman.core.json.FailReasonPayload;
import com.lingying.digitalhuman.core.json.FailReasonTranslator;
import com.lingying.digitalhuman.core.mq.MqAck;
import com.lingying.digitalhuman.core.mq.MqListener;
import com.lingying.digitalhuman.core.mq.MqMessage;
import com.lingying.digitalhuman.common.sse.SseNotifyTargets;
import com.lingying.digitalhuman.core.mq.msg.TextGenImageNotifyMsg;
import com.lingying.digitalhuman.core.mq.msg.TextGenImageTaskPayload;
import com.lingying.digitalhuman.taskqueue.TaskQueueService;
import com.lingying.digitalhuman.taskqueue.TaskQueueTypes;
import com.lingying.digitalhuman.integration.aliyun.OssService;
import com.lingying.digitalhuman.integration.ai.facade.AiIntegrationFacade;
import com.lingying.digitalhuman.integration.ai.dto.TextToImageRequest;
import com.lingying.digitalhuman.integration.ai.dto.TextToImageResult;
import com.lingying.digitalhuman.integration.volcengine.GptImageEditClient;
import com.lingying.digitalhuman.integration.volcengine.config.GptImageProperties;
import com.lingying.digitalhuman.schedule.service.IAssetImgService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/**
 * 图片任务异步消费者（复用文生图 topic，通过 taskType 分流）
 */
@Slf4j
@Component
public class TextGenImageTaskConsumer {

    private static final int STATUS_GENERATING = 0;
    private static final int STATUS_SUCCESS = 1;
    private static final int STATUS_FAILED = 2;

    @Resource
    Executor mqConsumerExecutor;
    @Resource
    @Qualifier("dhPollExecutor")
    Executor dhPollExecutor;
    @Resource
    IAssetImgService assetImgService;
    @Resource
    AiIntegrationFacade aiIntegrationFacade;
    @Resource
    OssService ossService;
    @Resource
    RedissonClient redissonClient;
    @Resource
    TaskQueueService taskQueueService;
    @Resource
    GptImageEditClient gptImageEditClient;
    @Resource
    GptImageProperties gptImageProperties;

    @MqListener(topic = MqTopicConstants.TEXT_GEN_IMAGE_TASK, group = "text-gen-image", batchSize = 5)
    public void handleTextGenImage(List<MqMessage<String>> messages) {
        if (messages == null || messages.isEmpty()) {
            return;
        }

        log.info(">>>> 收到文生图任务，本批次共 {} 条", messages.size());
        List<CompletableFuture<Void>> futures = new ArrayList<>();

        for (MqMessage<String> message : messages) {
            if (StrUtil.isBlank(message.getPayload())) {
                continue;
            }
            TextGenImageTaskPayload payload = JSON.parseObject(message.getPayload(), TextGenImageTaskPayload.class);
            Executor taskExecutor = resolveTaskExecutor(payload);

            CompletableFuture<Void> future = CompletableFuture.runAsync(BizTraceContext.wrap(() -> {
                try {
                    boolean shouldAck = processSingleTask(payload);
                    if (shouldAck) {
                        MqAck ack = (MqAck) message.getHeaders().get("ACK");
                        if (ack != null) {
                            ack.acknowledge();
                            log.info(">>>> 文生图任务 {} 已 ACK", payload.getImgTaskId());
                        }
                    } else {
                        log.warn(">>>> 文生图任务 {} 未 ACK，等待重试", payload.getImgTaskId());
                    }
                } catch (Exception e) {
                    log.error(">>>> 文生图任务处理发生未知异常", e);
                }
            }), taskExecutor);

            futures.add(future);
        }

        try {
            CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
        } catch (Exception e) {
            log.error("等待文生图批处理完成时异常", e);
        }
    }

    private boolean processSingleTask(TextGenImageTaskPayload payload) {
        Long imgTaskId = payload.getImgTaskId();
        if (imgTaskId == null) {
            log.warn(">>>> 文生图任务缺少 imgTaskId，跳过并 ACK");
            return true;
        }
        BizTraceContext.setTextGenImage(imgTaskId, BizStep.TEXT_GEN_IMAGE);

        AssetImg task = null;
        try {
            task = assetImgService.getById(imgTaskId);
            if (task == null || ObjUtil.equals(task.getIsDeleted(), 1)) {
                log.warn(">>>> 文生图任务 {} 不存在，跳过并 ACK", imgTaskId);
                return true;
            }
            if (ObjUtil.equals(task.getStatus(), STATUS_SUCCESS)) {
                log.warn(">>>> 文生图任务 {} 已成功，跳过并 ACK", imgTaskId);
                return true;
            }
            if (ObjUtil.equals(task.getStatus(), STATUS_FAILED)) {
                log.warn(">>>> 文生图任务 {} 已失败，跳过并 ACK", imgTaskId);
                return true;
            }

            AssetImgTaskTypeEnum taskType = resolveTaskType(task, payload);
            // 标记 t_sys_task_queue 为生成中
            taskQueueService.markProcessing(resolveTaskQueueType(taskType), imgTaskId);
            // 同 topic 分流：TEXT_GEN 保持原逻辑；IMG_OPTIMIZE 调用 gpt-image-2 edits 并统一回写到 t_asset_img.img_url。
            String imageUrl = switch (taskType) {
                case IMG_OPTIMIZE -> processOptimizeImage(payload, task, imgTaskId);
                case TEXT_GEN -> processTextGenImage(payload, task, imgTaskId);
            };

            boolean updated = assetImgService.update(new LambdaUpdateWrapper<AssetImg>()
                    .eq(AssetImg::getId, imgTaskId)
                    .eq(AssetImg::getStatus, STATUS_GENERATING)
                    .set(AssetImg::getImgUrl, imageUrl)
                    .set(AssetImg::getErrorMsg, null)
                    .set(AssetImg::getStatus, STATUS_SUCCESS));
            if (!updated) {
                log.warn(">>>> 文生图任务 {} 状态已变更，跳过成功更新", imgTaskId);
            } else {
                log.info(">>>> 图片任务 {} 完成, taskType={}, userId={}, ossUrl={}",
                        imgTaskId, taskType.getCode(), payload.getUserId(), imageUrl);
                taskQueueService.settle(resolveTaskQueueType(taskType), imgTaskId, true);
                publishResult(payload, STATUS_SUCCESS, imageUrl, null);
            }
            return true;
        } catch (BusinessException ex) {
            FailReasonPayload failPayload = FailReasonTranslator.translateSystemReason(
                    ex.getMessage(), FailReasonDomain.TEXT_GEN_IMAGE);
            log.warn(">>>> 文生图任务 {} 业务失败: userReason={}, detail={}", imgTaskId,
                    failPayload.getUserReason(), ScheduleLogUtils.truncate(failPayload.getSystemFailReason(), 500));
            markFailed(payload, task, failPayload.getUserReason());
            return true;
        } catch (Exception ex) {
            log.error(">>>> 文生图任务 {} 系统异常", imgTaskId, ex);
            markFailed(payload, task, "图片处理服务异常，请稍后重试");
            return true;
        } finally {
            BizTraceContext.clear();
        }
    }

    private void markFailed(TextGenImageTaskPayload payload, AssetImg task, String reason) {
        Long imgTaskId = payload.getImgTaskId();
        String safeReason = ScheduleLogUtils.truncate(reason, 1000);
        log.warn(">>>> 文生图任务 {} 失败: {}", imgTaskId, safeReason);
        assetImgService.update(new LambdaUpdateWrapper<AssetImg>()
                .eq(AssetImg::getId, imgTaskId)
                .in(AssetImg::getStatus, STATUS_GENERATING)
                .set(AssetImg::getErrorMsg, safeReason)
                .set(AssetImg::getStatus, STATUS_FAILED));
        AssetImgTaskTypeEnum taskType = task == null
                ? AssetImgTaskTypeEnum.fromCode(payload.getTaskType())
                : resolveTaskType(task, payload);
        taskQueueService.settle(resolveTaskQueueType(taskType), imgTaskId, false);
        publishResult(payload, STATUS_FAILED, null, safeReason);
    }

    private AssetImgTaskTypeEnum resolveTaskType(AssetImg task, TextGenImageTaskPayload payload) {
        return AssetImgTaskTypeResolver.resolve(task.getTaskType(), payload.getTaskType());
    }

    private String processTextGenImage(TextGenImageTaskPayload payload, AssetImg task, Long imgTaskId) {
        String aiProviderCode = StrUtil.isNotBlank(payload.getAiProviderCode())
                ? payload.getAiProviderCode()
                : task.getAiProviderCode();
        TextToImageResult result = aiIntegrationFacade.generateImage(
                aiProviderCode,
                TextToImageRequest.builder()
                        .prompt(payload.getPrompt())
                        .model(payload.getModelCode())
                        .aspectRatio(payload.getAspectRatio())
                        .build()
        );
        String volcImageUrl = result.getImages().stream()
                .map(TextToImageResult.GeneratedImage::getUrl)
                .filter(StrUtil::isNotBlank)
                .findFirst()
                .orElse(null);
        if (StrUtil.isBlank(volcImageUrl)) {
            throw BusinessException.error("文生图成功但未返回可访问的图片地址");
        }
        return ossService.uploadFromUrl(volcImageUrl, "lingying/digital-human/text-gen-image", imgTaskId);
    }

    private String processOptimizeImage(TextGenImageTaskPayload payload, AssetImg task, Long imgTaskId) {
        String sourceImgUrl = StrUtil.blankToDefault(task.getSourceImgUrl(), payload.getSourceImgUrl());
        if (StrUtil.isBlank(sourceImgUrl)) {
            throw BusinessException.error("图片优化缺少源图地址");
        }
        if (StrUtil.isNotBlank(task.getSourceImgUrl())
                && StrUtil.isNotBlank(payload.getSourceImgUrl())
                && !task.getSourceImgUrl().trim().equals(payload.getSourceImgUrl().trim())) {
            throw BusinessException.error("任务数据异常");
        }
        String optimizePrompt = StrUtil.blankToDefault(
                payload.getOptimizePrompt(), gptImageProperties.getDefaultOptimizePrompt());
        GptImageEditClient.OptimizeResult result = gptImageEditClient.optimizeImage(
                sourceImgUrl,
                optimizePrompt,
                payload.getSize(),
                payload.getQuality(),
                payload.getResponseFormat());
        if (result.getImageBytes() == null || result.getImageBytes().length == 0) {
            throw BusinessException.error("图片优化未返回可用图片");
        }
        String objectKey = "lingying/digital-human/optimize-image/" + imgTaskId + "/" + UUID.randomUUID() + ".png";
        return ossService.uploadBytes(result.getImageBytes(), objectKey, "image/png");
    }

    private Executor resolveTaskExecutor(TextGenImageTaskPayload payload) {
        AssetImgTaskTypeEnum taskType = AssetImgTaskTypeEnum.fromCode(payload.getTaskType());
        return taskType == AssetImgTaskTypeEnum.IMG_OPTIMIZE ? dhPollExecutor : mqConsumerExecutor;
    }

    private String resolveTaskQueueType(AssetImgTaskTypeEnum taskType) {
        return taskType == AssetImgTaskTypeEnum.IMG_OPTIMIZE
                ? TaskQueueTypes.IMG_OPTIMIZE
                : TaskQueueTypes.TEXT_GEN_IMAGE;
    }

    private void publishResult(TextGenImageTaskPayload payload, int status, String imgUrl, String reason) {
        if (payload.getImgTaskId() == null || !SseNotifyTargets.canPush(payload.getUserId(), payload.getSseId())) {
            log.debug(">>>> 文生图任务 {} 无 userId/sseId，跳过结果广播", payload.getImgTaskId());
            return;
        }
        TextGenImageNotifyMsg msg = new TextGenImageNotifyMsg();
        msg.setUserId(payload.getUserId());
        msg.setSseId(payload.getSseId());
        msg.setTaskId(String.valueOf(payload.getImgTaskId()));
        msg.setStatus(status);
        msg.setImgUrl(imgUrl);
        msg.setReason(reason);
        redissonClient.getTopic(MqTopicConstants.TEXT_GEN_IMAGE_RESULT).publish(JSON.toJSONString(msg));
        if (status == STATUS_FAILED) {
            log.warn(">>>> 文生图任务 {} 失败已广播 SSE reason={}", payload.getImgTaskId(),
                    ScheduleLogUtils.truncate(reason, 200));
        }
    }
}
