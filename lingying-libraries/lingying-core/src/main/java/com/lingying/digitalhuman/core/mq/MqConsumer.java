package com.lingying.digitalhuman.core.mq;

import org.springframework.stereotype.Component;

import java.lang.annotation.*;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Component
public @interface MqConsumer {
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