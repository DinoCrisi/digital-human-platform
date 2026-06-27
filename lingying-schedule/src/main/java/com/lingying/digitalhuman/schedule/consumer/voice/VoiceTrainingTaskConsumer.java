package com.lingying.digitalhuman.schedule.consumer.voice;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.common.trace.BizStep;
import com.lingying.digitalhuman.common.trace.BizTraceContext;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.core.entity.AssetVoice;
import com.lingying.digitalhuman.core.mq.MqAck;
import com.lingying.digitalhuman.core.mq.MqListener;
import com.lingying.digitalhuman.core.mq.MqMessage;
import com.lingying.digitalhuman.core.mq.msg.VideoAuditNotifyMsg;
import com.lingying.digitalhuman.core.mq.msg.VoiceTrainingTaskPayload;
import com.lingying.digitalhuman.schedule.service.IAssetDigitalHumanService;
import com.lingying.digitalhuman.schedule.service.IAssetVoiceService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RedissonClient;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/**
 * 声音训练任务消费者
 */
@Slf4j
@Component
public class VoiceTrainingTaskConsumer {

    @Resource
    Executor mqConsumerExecutor;
    @Resource
    IAssetDigitalHumanService digitalHumanService;
    @Resource
    IAssetVoiceService assetVoiceService;
    @Resource
    RedissonClient redissonClient;
    @MqListener(topic = MqTopicConstants.TRAINING_VOICE_TASK, group = "voice-training", batchSize = 10)
    public void handleVoiceTraining(List<MqMessage<String>> messages) {
        if (messages == null || messages.isEmpty()) return;

        log.info(">>>> 收到声音训练任务，本批次共 {} 条", messages.size());
        List<CompletableFuture<Void>> futures = new ArrayList<>();

        for (MqMessage<String> message : messages) {
            if (StrUtil.isBlank(message.getPayload())) continue;

            VoiceTrainingTaskPayload payload = JSON.parseObject(message.getPayload(), VoiceTrainingTaskPayload.class);

            // 提交到线程池异步处理单个任务
            CompletableFuture<Void> future = CompletableFuture.runAsync(BizTraceContext.wrap(() -> {
                try {
                    boolean shouldAck = processSingleTask(payload);

                    if (shouldAck) {
                        MqAck individualAck = (MqAck) message.getHeaders().get("ACK");
                        if (individualAck != null) {
                            individualAck.acknowledge();
                            log.info(">>>> 声音训练任务 {} 消费结束，已手动 ACK", payload.getVoiceId());
                        }
                    } else {
                        log.warn(">>>> 声音训练任务 {} 处理未通过，拒绝 ACK，等待 MQ 重新投递", payload.getVoiceId());
                    }
                } catch (Exception e) {
                    log.error(">>>> 处理队列消息发生未知严重异常，拒绝 ACK", e);
                }
            }), mqConsumerExecutor);

            futures.add(future);
        }

        try {
            CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
            log.info(">>>> 本批次 {} 条声音训练任务完成调度", messages.size());
        } catch (Exception e) {
            log.error("等待批处理声音任务完成时发生异常", e);
        }
    }

    /**
     * 处理单个声音训练任务
     */
    private boolean processSingleTask(VoiceTrainingTaskPayload payload) {
        Long voiceId = payload.getVoiceId();
        String taskId = payload.getTaskId();
        String sseId = payload.getSseId();
        BizTraceContext.setVoice(voiceId, BizStep.VOICE_TRAINING);

        try {
            AssetVoice voice = assetVoiceService.getById(voiceId);
            if (voice == null) {
                log.warn(">>>> 声音 ID {} 不存在，跳过本次任务并 ACK", voiceId);
                return true;
            }

            String audioUrl = voice.getAudioUrl();
            if (StrUtil.isBlank(audioUrl)) {
                throw BusinessException.error("训练音频地址为空");
            }

            log.info(">>>> 声音 {} 已不再调用第三方音色训练，直接标记可用（audioUrl 已就绪）", voiceId);

            assetVoiceService.update(new LambdaUpdateWrapper<AssetVoice>()
                    .eq(AssetVoice::getId, voiceId)
                    .in(AssetVoice::getStatus, 0, 1)
                    .set(AssetVoice::getStatus, 1)
                    .set(AssetVoice::getErrorMsg, null)
            );
            return true;

        } catch (BusinessException | DataIntegrityViolationException be) {
            log.error(">>>> 声音 {} 训练业务失败: {}", voiceId, be.getMessage());
            return handleFailure(voiceId, taskId, sseId, be.getMessage());

        } catch (Exception e) {
            log.error(">>>> 声音 {} 调用 Duix 训练接口抛出系统异常，准备重试", voiceId, e);
            return false;
        } finally {
            BizTraceContext.clear();
        }
    }

    /**
     * 处理训练失败的公共逻辑
     */
    private boolean handleFailure(Long voiceId, String taskId, String sseId, String errMsg) {
        log.warn(">>>> 声音训练失败 {}, taskId={}, msg={}",
                BizTraceContext.formatVoiceId(voiceId), taskId, cn.hutool.core.util.StrUtil.subPre(errMsg, 200));
        try {
            assetVoiceService.update(new LambdaUpdateWrapper<AssetVoice>()
                            .eq(AssetVoice::getId, voiceId)
                            .eq(AssetVoice::getStatus, 0)
                            .set(AssetVoice::getStatus, 2)
                    // 如果 AssetVoice 实体类有 errorMsg 字段，建议加上下面这行记录错误原因：
                    // .set(AssetVoice::getErrorMsg, errMsg)
            );

            // 通知前端失败
            // broadcastResult(taskId, voiceId, sseId, 2, "声音训练失败：" + errMsg);
            return true;
        } catch (Exception dbEx) {
            log.error(">>>> 更新声音训练失败状态遭遇数据库异常，必须保留 MQ！", dbEx);
            return false;
        }
    }

    /**
     * 广播结果通知Web端 (含成功和失败)
     */
    private void broadcastResult(String taskId, Long voiceId, String sseId, Integer status, String reason) {
        try {
            if (StrUtil.isBlank(taskId)) {
                return; // 没有 taskId 说明不需要通知
            }

            VideoAuditNotifyMsg msg = new VideoAuditNotifyMsg();
            msg.setTaskId(taskId);
            msg.setVideoId(String.valueOf(voiceId)); // 借用 videoId 字段传递 voiceId
            msg.setTrainingStatus(status);
            msg.setReason(reason);
            msg.setSseId(sseId);

            // 如果有专门的声音生成结果通知 Topic，请使用对应的常量
            String topic = MqTopicConstants.VIDEO_GEN_DH_RESULT;
            redissonClient.getTopic(topic).publish(JSON.toJSONString(msg));

            log.info(">>>> 声音 {} 广播训练结果成功, 当前状态: {}", voiceId, status);
        } catch (Exception e) {
            log.error(">>>> 声音 {} 广播训练结果失败", voiceId, e);
        }
    }
}