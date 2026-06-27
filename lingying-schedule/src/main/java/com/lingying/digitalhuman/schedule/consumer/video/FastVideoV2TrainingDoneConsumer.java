package com.lingying.digitalhuman.schedule.consumer.video;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.core.mq.MqAck;
import com.lingying.digitalhuman.core.mq.MqListener;
import com.lingying.digitalhuman.core.mq.MqMessage;
import com.lingying.digitalhuman.common.trace.BizTraceContext;
import com.lingying.digitalhuman.core.mq.msg.FastVideoV2TrainingDonePayload;
import com.lingying.digitalhuman.schedule.support.FastVideoV2TraceHelper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/**
 * 快速创作 v2：训练视频在调度侧训练结束后，通过 MQ 触发作品补全与常规视频生成投递。
 */
@Slf4j
@Component
public class FastVideoV2TrainingDoneConsumer {

    @Resource
    private Executor mqConsumerExecutor;
    @Resource
    private FastVideoV2ResumeHelper fastVideoV2ResumeHelper;
    @Resource
    private RedissonClient redissonClient;

    @MqListener(topic = MqTopicConstants.FAST_VIDEO_V2_TRAINING_DONE_TASK, group = "fast-video-v2-train-done", batchSize = 20)
    public void handleTrainingDone(List<MqMessage<String>> messages) {
        if (messages == null || messages.isEmpty()) {
            return;
        }
        log.info(">>>> 快速创作V2 视频训练结束，本批次 {} 条", messages.size());
        List<CompletableFuture<Void>> futures = new ArrayList<>();
        for (MqMessage<String> message : messages) {
            if (StrUtil.isBlank(message.getPayload())) {
                continue;
            }
            CompletableFuture<Void> future = CompletableFuture.runAsync(BizTraceContext.wrap(() -> {
                try {
                    boolean ok = processOne(message.getPayload());
                    if (ok) {
                        MqAck ack = (MqAck) message.getHeaders().get("ACK");
                        if (ack != null) {
                            ack.acknowledge();
                        }
                    }
                } catch (Exception e) {
                    log.error(">>>> 快速创作V2 训练结束消息消费未知异常，不 ACK", e);
                }
            }), mqConsumerExecutor);
            futures.add(future);
        }
        try {
            CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
        } catch (Exception e) {
            log.error(">>>> 快速创作V2 训练结束批次 join 异常", e);
        }
    }

    private boolean processOne(String raw) {
        FastVideoV2TrainingDonePayload p;
        try {
            p = JSON.parseObject(raw, FastVideoV2TrainingDonePayload.class);
        } catch (Exception e) {
            log.warn(">>>> 快速创作V2 训练结束消息解析失败，ACK 丢弃 body={}", StrUtil.subPre(raw, 200), e);
            return true;
        }
        Long vid = p.getTrainingVideoId();
        if (vid == null) {
            log.warn(">>>> 快速创作V2 训练结束缺少 trainingVideoId，ACK 丢弃");
            return true;
        }
        Boolean success = p.getSuccess();
        if (success == null) {
            log.warn(">>>> 快速创作V2 训练结束 success 为空，ACK 丢弃 trainingVideoId={}", vid);
            return true;
        }
        Long projectId = FastVideoV2TraceHelper.resolveProjectId(redissonClient, vid);
        FastVideoV2TraceHelper.applyResumeTrace(projectId, vid);
        try {
            log.info(">>>> 快速创作V2 训练结束处理 {}, success={}",
                    BizTraceContext.formatIds(projectId, vid), success);
            if (success) {
                fastVideoV2ResumeHelper.onTrainingSuccess(vid);
            } else {
                fastVideoV2ResumeHelper.onTrainingFailure(vid, p.getReason());
            }
            return true;
        } catch (Exception e) {
            log.error(">>>> 快速创作V2 续跑执行异常 {}", BizTraceContext.formatIds(projectId, vid), e);
            return false;
        } finally {
            BizTraceContext.clear();
        }
    }
}
