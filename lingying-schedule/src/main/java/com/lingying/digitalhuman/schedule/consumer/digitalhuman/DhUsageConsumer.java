package com.lingying.digitalhuman.schedule.consumer.digitalhuman;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.core.mq.MqBatchAck;
import com.lingying.digitalhuman.core.mq.MqListener;
import com.lingying.digitalhuman.core.mq.MqMessage;
import com.lingying.digitalhuman.core.mq.msg.DhUsageMessage;
import com.lingying.digitalhuman.schedule.service.impl.AssetDhUseCountServiceImpl;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 接收数字人被使用的消息，用于统计和推荐
 * 【集群安全版】基于 Redis Stream 的消费者组，保证多节点下消息不重复消费
 */
@Slf4j
@Component
public class DhUsageConsumer {

    @Resource
    private AssetDhUseCountServiceImpl assetDhUseCountService;

    /**
     * group = "dh-usage-group" 保证了集群模式下同一条消息只会被一个节点消费
     * batchSize = 50 可以一次性拉取多条，配合内存队列性能极高
     */
    @MqListener(topic = MqTopicConstants.DH_USAGE_TOPIC, group = "dh-usage-group", batchSize = 50)
    public void handleDhUsage(List<MqMessage<String>> messages, MqBatchAck batchAck) {
        if (messages == null || messages.isEmpty()) {
            return;
        }

        for (MqMessage<String> message : messages) {
            if (StrUtil.isBlank(message.getPayload())) {
                continue;
            }
            try {
                DhUsageMessage msg = JSON.parseObject(message.getPayload(), DhUsageMessage.class);
                if (msg.getUserId() == null || msg.getDigitalHumanId() == null) {
                    continue;
                }

                // 将消息扔进本地内存的缓冲队列，立刻返回
                assetDhUseCountService.aggregateInQueue(msg);

            } catch (Exception e) {
                log.error(">>>> 解析数字人使用统计 MQ 消息发生异常, payload: {}", message.getPayload(), e);
            }
        }

        // 数据已经安全放入内存队列，直接进行批量 ACK，告诉 Redis 这批消息处理完了
        if (batchAck != null) {
            batchAck.acknowledge();
        }
    }
}