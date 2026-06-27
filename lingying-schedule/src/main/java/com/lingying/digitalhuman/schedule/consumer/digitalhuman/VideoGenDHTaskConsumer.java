package com.lingying.digitalhuman.schedule.consumer.digitalhuman;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.lingying.digitalhuman.common.constants.LockKeyConstants;
import com.lingying.digitalhuman.common.trace.BizStep;
import com.lingying.digitalhuman.common.trace.BizTraceContext;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.taskqueue.TaskQueueService;
import com.lingying.digitalhuman.taskqueue.TaskQueueTypes;
import com.lingying.digitalhuman.core.mq.MqAck;
import com.lingying.digitalhuman.core.mq.MqListener;
import com.lingying.digitalhuman.core.mq.MqMessage;
import com.lingying.digitalhuman.core.mq.msg.DigitalHumanVideoGenPayload;
import com.lingying.digitalhuman.core.vo.AssetDigitalHumanVo;
import com.lingying.digitalhuman.schedule.service.IAssetDigitalHumanService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RedissonClient;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

/**
 * 视频生数字人消费者
 *
 * @since: 2026/5/12
 */
@Slf4j
@Component
public class VideoGenDHTaskConsumer {

    @Resource
    Executor mqConsumerExecutor;
    @Resource
    IAssetDigitalHumanService digitalHumanService;
    @Resource
    RedissonClient redissonClient;
    @Resource
    VideoGenDhTrainHelper videoGenDhTrainHelper;
    @Resource
    DigitalHumanGenTaskSupport genTaskSupport;
    @Resource
    TaskQueueService taskQueueService;

    @MqListener(topic = MqTopicConstants.VIDEO_GEN_DH_TASK, group = "digital-human-generation", batchSize = 10)
    public void handleVideoGenDH(List<MqMessage<String>> messages) {
        if (messages == null || messages.isEmpty()) return;

        log.info(">>>> 收到视频生数字人任务，本批次共 {} 条", messages.size());
        List<CompletableFuture<Void>> futures = new ArrayList<>();

        for (MqMessage<String> message : messages) {
            if (StrUtil.isBlank(message.getPayload())) continue;

            DigitalHumanVideoGenPayload payload = JSON.parseObject(message.getPayload(), DigitalHumanVideoGenPayload.class);

            CompletableFuture<Void> future = CompletableFuture.runAsync(BizTraceContext.wrap(() -> {
                try {
                    boolean shouldAck = processSingleTask(payload);

                    if (shouldAck) {
                        MqAck individualAck = (MqAck) message.getHeaders().get("ACK");
                        if (individualAck != null) {
                            individualAck.acknowledge();
                            log.info(">>>> 数字人生成任务 {} 消费结束，已手动 ACK", payload.getDigitalHumanId());
                        }
                    } else {
                        log.warn(">>>> 数字人生成任务 {} 处理未通过，拒绝 ACK，等待 MQ 重新投递", payload.getDigitalHumanId());
                    }
                } catch (Exception e) {
                    log.error(">>>> 处理队列消息发生未知严重异常，拒绝 ACK", e);
                }
            }), mqConsumerExecutor);

            futures.add(future);
        }

        try {
            CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
            log.info(">>>> 本批次 {} 条视频生数字人任务完成调度", messages.size());
        } catch (Exception e) {
            log.error("等待批处理任务完成时发生异常", e);
        }
    }

    /**
     * 处理单个视频生数字人任务
     */
    private boolean processSingleTask(DigitalHumanVideoGenPayload payload) {
        Long digitalHumanId = payload.getDigitalHumanId();
        String taskId = payload.getTaskId();
        String sseId = payload.getSseId();
        Long userId = payload.getUserId();
        String lockKey = LockKeyConstants.DH_GEN_COMPENSATE.formatted(digitalHumanId);
        var lock = redissonClient.getLock(lockKey);
        boolean acquired = false;
        BizTraceContext.setDigitalHuman(digitalHumanId, BizStep.DH_PIPELINE);

        try {
            acquired = lock.tryLock(0, 30, TimeUnit.MINUTES);
            if (!acquired) {
                log.warn(">>>> 数字人 {} 正在被其他流程处理（补偿Job），直接ACK由补偿Job处理", digitalHumanId);
                return true;
            }
            AssetDigitalHumanVo digitalHuman = digitalHumanService.getVoById(digitalHumanId, userId);
            if (genTaskSupport.shouldSkipAndAck(digitalHuman, digitalHumanId)) {
                return true;
            }

            taskQueueService.markProcessing(TaskQueueTypes.VIDEO_GEN_DH, digitalHumanId);

            String trainingVideoUrl = digitalHuman.getTrainingVideoUrl();
            if (StrUtil.isBlank(trainingVideoUrl)) {
                throw BusinessException.error("训练视频地址为空");
            }

            videoGenDhTrainHelper.trainFromExistingVideo(digitalHuman, userId);
            genTaskSupport.clearMqRetryCounter(digitalHumanId);
            genTaskSupport.broadcastResult(taskId, sseId, digitalHumanId, 1, "数字人生成成功", trainingVideoUrl);
            return true;

        } catch (BusinessException | DataIntegrityViolationException be) {
            log.error(">>>> 数字人 {} 生成业务失败: {}", digitalHumanId, be.getMessage());
            return genTaskSupport.finalizeFailure(taskId, sseId, digitalHumanId, be.getMessage());

        } catch (Exception e) {
            // 此类异常由 DigitalHumanGenStuckCompensationJob 负责补偿重试及超时兜底（含 settle 退点），
            // 因此直接 ACK 释放消息。
            log.error(">>>> 数字人 {} 调用 Duix 生成接口抛出系统异常，准备重试", digitalHumanId, e);
            return true; // 直接 ACK，由业务补偿 Job 负责后续处理
        } finally {
            if (acquired && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
            BizTraceContext.clear();
        }
    }
}
