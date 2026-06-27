package com.lingying.digitalhuman.core.mq;

import java.util.List;

/**
 * 批量监听器
 *
 * @since: 2026/4/30
 */
public interface MqBatchListener<T> {
    /**
     * 批量业务逻辑处理
     *
     * @param messages 消息列表
     * @param ack      确认句柄，业务处理完后调用 ack.acknowledge() 将批量 ACK
     */
    void onMessageBatch(List<MqMessage<T>> messages, MqBatchAck ack);
}
