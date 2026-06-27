package com.lingying.digitalhuman.schedule.consumer.digitalhuman;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.lingying.digitalhuman.common.constants.LockKeyConstants;
import com.lingying.digitalhuman.common.trace.BizStep;
import com.lingying.digitalhuman.common.trace.BizTraceContext;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.core.entity.AssetDigitalHuman;
import com.lingying.digitalhuman.taskqueue.TaskQueueService;
import com.lingying.digitalhuman.taskqueue.TaskQueueTypes;
import com.lingying.digitalhuman.core.mq.MqAck;
import com.lingying.digitalhuman.core.mq.MqListener;
import com.lingying.digitalhuman.core.mq.MqMessage;
import com.lingying.digitalhuman.core.mq.msg.DigitalHumanImgGenPayload;
import com.lingying.digitalhuman.core.vo.AssetDigitalHumanVo;
import com.lingying.digitalhuman.schedule.service.IAssetDigitalHumanService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

/**
 * 图生数字人：用户上传真人照片 → 图生视频（火山 Seedance）→ Duix 数字人训练
 */
@Slf4j
@Component
public class ImgGenDHTaskConsumer {

    @Resource
    Executor mqConsumerExecutor;
    @Resource
    IAssetDigitalHumanService digitalHumanService;
    @Resource
    RedissonClient redissonClient;
    @Resource
    DigitalHumanGenTaskSupport genTaskSupport;
    @Resource
    DigitalHumanGenPipeline digitalHumanGenPipeline;
    @Resource
    TaskQueueService taskQueueService;

    @MqListener(topic = MqTopicConstants.IMG_GEN_DH_TASK, group = "img-gen-digital-human", batchSize = 5)
    public void handleImgGenDH(List<MqMessage<String>> messages) {
        if (messages == null || messages.isEmpty()) {
            return;
        }

        log.info(">>>> 收到图生数字人任务，本批次共 {} 条", messages.size());
        List<CompletableFuture<Void>> futures = new ArrayList<>();

        for (MqMessage<String> message : messages) {
            if (StrUtil.isBlank(message.getPayload())) {
                continue;
            }
            DigitalHumanImgGenPayload payload = JSON.parseObject(message.getPayload(), DigitalHumanImgGenPayload.class);

            CompletableFuture<Void> future = CompletableFuture.runAsync(BizTraceContext.wrap(() -> {
                try {
                    boolean shouldAck = processSingleTask(payload);
                    if (shouldAck) {
                        MqAck ack = (MqAck) message.getHeaders().get("ACK");
                        if (ack != null) {
                            ack.acknowledge();
                            log.info(">>>> 图生数字人任务 {} 已 ACK", payload.getDigitalHumanId());
                        }
                    } else {
                        log.warn(">>>> 图生数字人任务 {} 未 ACK，等待重试", payload.getDigitalHumanId());
                    }
                } catch (Exception e) {
                    log.error(">>>> 图生数字人任务处理发生未知异常", e);
                }
            }), mqConsumerExecutor);

            futures.add(future);
        }

        try {
            CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
        } catch (Exception e) {
            log.error("等待图生数字人批处理完成时异常", e);
        }
    }

    private boolean processSingleTask(DigitalHumanImgGenPayload payload) {
        Long digitalHumanId = payload.getDigitalHumanId();
        Long userId = payload.getUserId();
        String taskId = payload.getTaskId();
        String sseId = payload.getSseId();
        String lockKey = LockKeyConstants.DH_GEN_COMPENSATE.formatted(digitalHumanId);
        RLock lock = redissonClient.getLock(lockKey);
        boolean acquired = false;
        BizTraceContext.setDigitalHuman(digitalHumanId, BizStep.DH_PIPELINE);

        try {
            // 锁租期缩至 5 分钟（仅覆盖提交火山阶段），不再等到轮询结束
            acquired = lock.tryLock(0, 5, TimeUnit.MINUTES);
            if (!acquired) {
                log.warn(">>>> 数字人 {} 正在被其他流程处理（补偿Job），直接ACK由补偿Job处理", digitalHumanId);
                return true;
            }
            if (StrUtil.isNotBlank(payload.getLicencesVideoUrl())) {
                log.info(">>>> 数字人 {} 收到授权视频 URL（当前未启用校验）", digitalHumanId);
            }

            AssetDigitalHumanVo digitalHuman = digitalHumanService.getVoById(digitalHumanId, userId);
            if (genTaskSupport.shouldSkipAndAck(digitalHuman, digitalHumanId)) {
                return true;
            }

            taskQueueService.markProcessing(TaskQueueTypes.IMG_GEN_DH, digitalHumanId);

            AssetDigitalHuman dh = digitalHumanService.getById(digitalHumanId);
            if (dh == null) {
                throw BusinessException.error("数字人不存在");
            }

            DigitalHumanGenPipeline.ResumeStage stage = digitalHumanGenPipeline.resolveResumeStage(dh);
            if (stage == DigitalHumanGenPipeline.ResumeStage.DUIX_TRAIN_ONLY) {
                // 无火山轮询：同步执行（仅 Duix 训练）
                digitalHumanGenPipeline.resumeFromCurrentState(dh, userId, taskId, sseId);
            } else if (stage == DigitalHumanGenPipeline.ResumeStage.VOLC_POLL_THEN_TRAIN) {
                // 已有火山任务：异步续轮询。刷新 updatedAt 重置补偿计时器
                digitalHumanGenPipeline.fireAsyncPollOnly(dh, userId, taskId, sseId);
                digitalHumanGenPipeline.refreshUpdatedAt(digitalHumanId);
            } else {
                // VOLC_FROM_SCRATCH：提交火山 + 异步轮询
                digitalHumanGenPipeline.submitVolcAndFireAsync(dh, userId, taskId, sseId);
            }

            genTaskSupport.clearMqRetryCounter(digitalHumanId);
            return true;

        } catch (BusinessException | DataIntegrityViolationException e) {
            if (DigitalHumanGenTaskSupport.isLikelyConcurrentConflict(e.getMessage())) {
                log.warn(">>>> 数字人 {} 图生数字人并发冲突，等待重试: {}", digitalHumanId, e.getMessage());
                return false;
            }
            log.error(">>>> 数字人 {} 图生数字人业务失败: {}", digitalHumanId, e.getMessage());
            return genTaskSupport.finalizeFailure(taskId, sseId, digitalHumanId, e.getMessage());
        } catch (Exception e) {
            // 此类异常由 DigitalHumanGenStuckCompensationJob 负责补偿重试及超时兜底（含 settle 退点），
            // 因此直接 ACK 释放消息。
            log.error(">>>> 数字人 {} 图生数字人系统异常", digitalHumanId, e);
            return true; // 直接 ACK，由业务补偿 Job 负责后续处理
        } finally {
            if (acquired && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
            BizTraceContext.clear();
        }
    }
}
