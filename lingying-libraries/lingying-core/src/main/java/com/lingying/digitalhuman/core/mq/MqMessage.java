package com.lingying.digitalhuman.core.mq;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.Map;

/**
 * 统一的消息包装类
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class MqMessage<T> implements Serializable {

    /**
     * 消息ID
     **/
    private String messageId;

    /**
     * 消息内容
     **/
    private T payload;

    /**
     * 用于存储 Header 等额外信息
     **/
    private Map<String, Object> headers;
}