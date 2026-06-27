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
import com.lingying.digitalhuman.core.mq.msg.DigitalHumanTextGenPayload;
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
 * 文字生数字人：图生视频（火山 Seedance）→ Duix 数字人训练
 */
@Slf4j
@Component
public class TextGenDHTaskConsumer {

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

    @MqListener(topic = MqTopicConstants.TEXT_GEN_DH_TASK, group = "text-gen-digital-human", batchSize = 5)
    public void handleTextGenDH(List<MqMessage<String>> messages) {
        if (messages == null || messages.isEmpty()) {
            return;
        }

        log.info(">>>> 收到文字生数字人任务，本批次共 {} 条", messages.size());
        List<CompletableFuture<Void>> futures = new ArrayList<>();

        for (MqMessage<String> message : messages) {
            if (StrUtil.isBlank(message.getPayload())) {
                continue;
            }
            DigitalHumanTextGenPayload payload = JSON.parseObject(message.getPayload(), DigitalHumanTextGenPayload.class);

            CompletableFuture<Void> future = CompletableFuture.runAsync(BizTraceContext.wrap(() -> {
                try {
                    boolean shouldAck = processSingleTask(payload);
                    if (shouldAck) {
                        MqAck ack = (MqAck) message.getHeaders().get("ACK");
                        if (ack != null) {
                            ack.acknowledge();
                            log.info(">>>> [ACK-DECISION] topic={} digitalHumanId={} decision=ACK reason=SUCCESS_OR_FINAL_FAILURE",
                                    MqTopicConstants.TEXT_GEN_DH_TASK, payload.getDigitalHumanId());
                        }
                    } else {
                        log.warn(">>>> [ACK-DECISION] topic={} digitalHumanId={} decision=NACK_RETRY reason=RECOVERABLE_SYSTEM_FAILURE",
                                MqTopicConstants.TEXT_GEN_DH_TASK, payload.getDigitalHumanId());
                    }
                } catch (Exception e) {
                    log.error(">>>> 文字生数字人任务处理发生未知异常", e);
                }
            }), mqConsumerExecutor);

            futures.add(future);
        }

        try {
            CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
        } catch (Exception e) {
            log.error("等待文字生数字人批处理完成时异常", e);
        }
    }

    private boolean processSingleTask(DigitalHumanTextGenPayload payload) {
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
            AssetDigitalHumanVo digitalHuman = digitalHumanService.getVoById(digitalHumanId, userId);
            if (genTaskSupport.shouldSkipAndAck(digitalHuman, digitalHumanId)) {
                return true;
            }

            taskQueueService.markProcessing(TaskQueueTypes.TEXT_GEN_DH, digitalHumanId);

            AssetDigitalHuman dh = digitalHumanService.getById(digitalHumanId);
            if (dh == null) {
                throw BusinessException.error("数字人不存在");
            }

            DigitalHumanGenPipeline.ResumeStage stage = digitalHumanGenPipeline.resolveResumeStage(dh);
            if (stage == DigitalHumanGenPipeline.ResumeStage.DUIX_TRAIN_ONLY) {
                digitalHumanGenPipeline.resumeFromCurrentState(dh, userId, taskId, sseId);
            } else if (stage == DigitalHumanGenPipeline.ResumeStage.VOLC_POLL_THEN_TRAIN) {
                digitalHumanGenPipeline.fireAsyncPollOnly(dh, userId, taskId, sseId);
                digitalHumanGenPipeline.refreshUpdatedAt(digitalHumanId);
            } else {
                digitalHumanGenPipeline.submitVolcAndFireAsync(dh, userId, taskId, sseId);
            }

            genTaskSupport.clearMqRetryCounter(digitalHumanId);
            return true;

        } catch (BusinessException | DataIntegrityViolationException e) {
            if (DigitalHumanGenTaskSupport.isLikelyConcurrentConflict(e.getMessage())) {
                log.warn(">>>> 数字人 {} 文字生数字人并发冲突，等待重试: {}", digitalHumanId, e.getMessage());
                return false;
            }
            log.error(">>>> 数字人 {} 文字生数字人业务失败: {}", digitalHumanId, e.getMessage());
            return genTaskSupport.finalizeFailure(taskId, sseId, digitalHumanId, e.getMessage());
        } catch (Exception e) {
            // 此类异常由 DigitalHumanGenStuckCompensationJob 负责补偿重试及超时兜底（含 settle 退点），
            // 因此直接 ACK 释放消息。
            log.error(">>>> 数字人 {} 文字生数字人系统异常", digitalHumanId, e);
            return true; // 直接 ACK，由业务补偿 Job 负责后续处理
        } finally {
            if (acquired && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
            BizTraceContext.clear();
        }
    }
}
