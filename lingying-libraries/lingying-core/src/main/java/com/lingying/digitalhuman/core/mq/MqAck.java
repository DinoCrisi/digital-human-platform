package com.lingying.digitalhuman.core.mq;

/**
 * 统一的消息确认接口
 */
public interface MqAck {

    /**
     * 确认消息处理成功
     */
    void acknowledge();

}