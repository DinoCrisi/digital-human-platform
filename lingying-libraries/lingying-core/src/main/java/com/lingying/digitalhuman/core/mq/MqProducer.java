package com.lingying.digitalhuman.core.mq;

/**
 * 统一的消息生产者接口
 */
public interface MqProducer {

    /**
     * 发送消息
     * @param topic 目标主题
     * @param data  消息载体对象
     */
    <T> void send(String topic, T data);

}