package com.lingying.digitalhuman.schedule.consumer.video;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.core.mq.MqAck;
import com.lingying.digitalhuman.core.mq.MqListener;
import com.lingying.digitalhuman.core.mq.MqMessage;
import com.lingying.digitalhuman.common.trace.BizStep;
import com.lingying.digitalhuman.common.trace.BizTraceContext;
import com.lingying.digitalhuman.core.mq.msg.SalesCreativeVideoTaskPayload;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

@Slf4j
@Component
public class SalesCreativeVideoTaskConsumer {

    @Resource
    private SalesCreativeOrchestrator orchestrator;
    @Resource
    private Executor mqConsumerExecutor;

    @MqListener(topic = MqTopicConstants.SALES_CREATIVE_VIDEO_TASK, group = "sales-creative-video", batchSize = 5)
    public void handleTask(List<MqMessage<String>> messages) {
        dispatch(messages, true);
    }

    @MqListener(topic = MqTopicConstants.SALES_CREATIVE_RESUME_TASK, group = "sales-creative-video", batchSize = 5)
    public void handleResume(List<MqMessage<String>> messages) {
        dispatch(messages, false);
    }

    private void dispatch(List<MqMessage<String>> messages, boolean start) {
        if (messages == null || messages.isEmpty()) {
            return;
        }
        List<CompletableFuture<Void>> futures = new ArrayList<>();
        for (MqMessage<String> message : messages) {
            if (StrUtil.isBlank(message.getPayload())) {
                continue;
            }
            SalesCreativeVideoTaskPayload payload =
                    JSON.parseObject(message.getPayload(), SalesCreativeVideoTaskPayload.class);
            CompletableFuture<Void> future = CompletableFuture.runAsync(BizTraceContext.wrap(() -> {
                Long projectId = payload.getProjectId();
                if (projectId != null) {
                    BizTraceContext.setSalesCreative(projectId,
                            start ? BizStep.SALES_ORCHESTRATE : BizStep.SALES_ORCHESTRATE, null);
                }
                try {
                    boolean shouldAck;
                    if (start) {
                        shouldAck = orchestrator.start(payload);
                    } else if (payload.getProjectId() != null) {
                        orchestrator.resume(payload.getProjectId());
                        shouldAck = true;
                    } else {
                        shouldAck = true;
                    }
                    if (shouldAck) {
                        MqAck ack = (MqAck) message.getHeaders().get("ACK");
                        if (ack != null) {
                            ack.acknowledge();
                        }
                    } else {
                        log.warn(">>>> 销售创作 MQ 未 ACK projectId={}，等待重试", payload.getProjectId());
                    }
                } catch (Exception e) {
                    log.error(">>>> 销售创作 MQ 消费异常 projectId={}", payload.getProjectId(), e);
                    orchestrator.failProject(payload.getProjectId(), payload.getSseId(), e.getMessage());
                    MqAck ack = (MqAck) message.getHeaders().get("ACK");
                    if (ack != null) {
                        ack.acknowledge();
                    }
                } finally {
                    BizTraceContext.clear();
                }
            }), mqConsumerExecutor);
            futures.add(future);
        }
        try {
            CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
        } catch (Exception e) {
            log.error(">>>> 销售创作批处理等待异常", e);
        }
    }
}
