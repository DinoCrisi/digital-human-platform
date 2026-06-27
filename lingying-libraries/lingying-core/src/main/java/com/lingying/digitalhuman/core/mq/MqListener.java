package com.lingying.digitalhuman.core.mq;

import org.springframework.context.event.EventListener;

import java.lang.annotation.*;

/**
 * 方法级别的 MQ 监听器注解
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface MqListener {

    /**
     * 主题 (Stream Key)
     */
    String topic();

    /**
     * 消费者组
     */
    String group();

    /**
     * 消费者名称
     */
    String consumer() default "worker-1";

    /**
     * 单次批量拉取的最大消息数
     */
    int batchSize() default 10;
}