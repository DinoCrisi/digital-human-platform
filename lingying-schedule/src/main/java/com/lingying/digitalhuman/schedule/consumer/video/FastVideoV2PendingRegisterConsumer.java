package com.lingying.digitalhuman.schedule.consumer.video;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.common.trace.BizRootType;
import com.lingying.digitalhuman.common.trace.BizStep;
import com.lingying.digitalhuman.common.trace.BizTraceContext;
import com.lingying.digitalhuman.core.mq.MqAck;
import com.lingying.digitalhuman.core.mq.MqListener;
import com.lingying.digitalhuman.core.mq.MqMessage;
import com.lingying.digitalhuman.core.mq.msg.FastVideoV2PendingPayload;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

/**
 * 快速创作 v2：消费 web 投递的「待训练恢复」登记，将上下文写入 Redis 供训练完成后续跑使用。
 */
@Slf4j
@Component
public class FastVideoV2PendingRegisterConsumer {

    @Resource
    private Executor mqConsumerExecutor;
    @Resource
    private RedissonClient redissonClient;

    @MqListener(topic = MqTopicConstants.FAST_VIDEO_V2_PENDING_REGISTER_TASK, group = "fast-video-v2-pending-register", batchSize = 20)
    public void handleRegister(List<MqMessage<String>> messages) {
        if (messages == null || messages.isEmpty()) {
            return;
        }
        log.info(">>>> 快速创作V2 训练视频，本批次 {} 条", messages.size());
        List<CompletableFuture<Void>> futures = new ArrayList<>();
        for (MqMessage<String> message : messages) {
            if (StrUtil.isBlank(message.getPayload())) {
                continue;
            }
            CompletableFuture<Void> future = CompletableFuture.runAsync(() -> {
                try {
                    boolean ok = processOne(message.getPayload());
                    if (ok) {
                        MqAck ack = (MqAck) message.getHeaders().get("ACK");
                        if (ack != null) {
                            ack.acknowledge();
                        }
                    }
                } catch (Exception e) {
                    log.error(">>>> 快速创作V2 登记消费未知异常，不 ACK", e);
                }
            }, mqConsumerExecutor);
            futures.add(future);
        }
        try {
            CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
        } catch (Exception e) {
            log.error(">>>> 快速创作V2 登记批次 join 异常", e);
        }
    }

    private boolean processOne(String raw) {
        FastVideoV2PendingPayload p;
        try {
            p = JSON.parseObject(raw, FastVideoV2PendingPayload.class);
        } catch (Exception e) {
            log.warn(">>>> 快速创作V2 登记消息解析失败，ACK 丢弃 body={}", StrUtil.subPre(raw, 200), e);
            return true;
        }
        if (p.getTrainingVideoId() == null) {
            log.warn(">>>> 快速创作V2 登记缺少 trainingVideoId，ACK 丢弃");
            return true;
        }
        if (p.getProjectId() == null || p.getUserId() == null) {
            log.warn(">>>> 快速创作V2 登记缺少 projectId/userId，ACK 丢弃 trainingVideoId={}", p.getTrainingVideoId());
            return true;
        }
        try {
            BizTraceContext.set(BizRootType.FAST_VIDEO_V2, p.getProjectId(),
                    BizStep.PENDING_REGISTER, p.getTrainingVideoId());
            redissonClient.getBucket(MqTopicConstants.redisFastVideoV2PendingKey(p.getTrainingVideoId()))
                    .set(JSON.toJSONString(p), 7, TimeUnit.DAYS);
            log.info(">>>> 快速创作V2 Redis 登记完成 trainingVideoId={}, projectId={}",
                    p.getTrainingVideoId(), p.getProjectId());
            return true;
        } catch (Exception e) {
            log.error(">>>> 快速创作V2 Redis 登记失败 trainingVideoId={}", p.getTrainingVideoId(), e);
            return false;
        } finally {
            BizTraceContext.clear();
        }
    }
}
