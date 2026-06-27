package com.lingying.digitalhuman.mq.redis;

import cn.hutool.core.util.IdUtil;
import com.lingying.digitalhuman.core.mq.MqAck;
import com.lingying.digitalhuman.core.mq.MqBatchAck;
import com.lingying.digitalhuman.core.mq.MqListener;
import com.lingying.digitalhuman.core.mq.MqMessage;
import com.lingying.digitalhuman.core.mq.MqProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.stream.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.util.CollectionUtils;
import org.springframework.util.ReflectionUtils;

import java.lang.reflect.Method;
import java.net.InetAddress;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Configuration
@RequiredArgsConstructor
@Slf4j
public class RedisMqAutoConfiguration implements SmartInitializingSingleton, DisposableBean {

    private final ApplicationContext applicationContext;
    private final StringRedisTemplate redisTemplate;
    private final List<Thread> pollerThreads = new ArrayList<>();
    private volatile boolean isRunning = true;

    // 集群环境下，当前节点的唯一标识
    private String instanceConsumerName;

    @Override
    public void afterSingletonsInstantiated() {
        // 1. 生成集群唯一的消费者名称 (例如: 192.168.1.100-a2b4c)
        this.instanceConsumerName = getLocalIp() + "-" + IdUtil.fastSimpleUUID().substring(0, 5);
        log.info(">>>> 正在初始化 Redis MQ 集群节点，当前节点标识: {}", instanceConsumerName);

        String[] beanNames = applicationContext.getBeanNamesForType(Object.class);
        for (String beanName : beanNames) {
            Object bean = applicationContext.getBean(beanName);
            Method[] methods = ReflectionUtils.getAllDeclaredMethods(bean.getClass());
            for (Method method : methods) {
                if (method.isAnnotationPresent(MqListener.class)) {
                    MqListener anno = method.getAnnotation(MqListener.class);
                    startBatchConsumerThread(anno, bean, method);
                }
            }
        }
    }

    private void startBatchConsumerThread(MqListener anno, Object bean, Method method) {
        ensureConsumerGroup(anno.topic(), anno.group());

        ReflectionUtils.makeAccessible(method);

        Thread pollerThread = new Thread(() -> {
            log.info(">>>> [集群消费] 节点 [{}] 开始监听 Topic: {}", instanceConsumerName, anno.topic());

            while (isRunning) {
                try {
                    // 读取 '>' 表示只读取未被任何消费者读取过的新消息，实现集群负载均衡
                    List<ObjectRecord<String, String>> records = redisTemplate.opsForStream().read(
                            String.class,
                            Consumer.from(anno.group(), instanceConsumerName),
                            StreamReadOptions.empty().count(anno.batchSize()).block(Duration.ofSeconds(2)),
                            StreamOffset.create(anno.topic(), ReadOffset.lastConsumed())
                    );

                    if (!CollectionUtils.isEmpty(records)) {
                        List<MqMessage<String>> messages = new ArrayList<>();
                        List<RecordId> recordIds = new ArrayList<>();

                        for (ObjectRecord<String, String> record : records) {
                            // 修复: 构造包含单条 ACK 回调的 headers 供业务端使用
                            Map<String, Object> headers = new HashMap<>();
                            MqAck individualAck = new RedisStreamAck(redisTemplate, anno.topic(), anno.group(), record.getId());
                            headers.put("ACK", individualAck);

                            // 组装 MqMessage (完美匹配构造函数：id, payload, headers)
                            messages.add(new MqMessage<>(record.getId().getValue(), record.getValue(), headers));
                            recordIds.add(record.getId());
                        }

                        // 修复: 使用内部类同时实现 MqAck 和 MqBatchAck 接口
                        // 这样不管业务端的 Listener 方法参数写的是 MqAck 还是 MqBatchAck，反射 invoke 都不会报错
                        class BatchAckImpl implements MqAck, MqBatchAck {
                            @Override
                            public void acknowledge() {
                                RecordId[] idArray = recordIds.toArray(new RecordId[0]);
                                redisTemplate.opsForStream().acknowledge(anno.topic(), anno.group(), idArray);
                            }
                        }
                        BatchAckImpl batchAck = new BatchAckImpl();

                        // 动态识别参数数量，增强方法调用的容错性
                        int paramCount = method.getParameterCount();
                        if (paramCount == 1) {
                            method.invoke(bean, messages);
                        } else if (paramCount == 2) {
                            method.invoke(bean, messages, batchAck);
                        } else {
                            log.warn("不支持的监听器参数数量: {}", paramCount);
                        }
                    }
                } catch (Exception e) {
                    if (isRunning) {
                        if (isNoGroupException(e)) {
                            log.warn(">>>> [集群消费] topic={} group={} 消费者组不存在，尝试自动修复",
                                    anno.topic(), anno.group());
                            ensureConsumerGroup(anno.topic(), anno.group());
                        } else {
                            log.error("Redis Stream 集群拉取异常, topic: {}", anno.topic(), e);
                        }
                        try {
                            Thread.sleep(2000);
                        } catch (InterruptedException ex) {
                            Thread.currentThread().interrupt();
                        }
                    }
                }
            }
        }, "RedisMQ-" + anno.topic());

        pollerThread.start();
        pollerThreads.add(pollerThread);
    }

    private void ensureConsumerGroup(String topic, String group) {
        try {
            // 说明：当 stream 不存在时会抛异常；首次有消息写入后再次调用即可成功创建组
            redisTemplate.opsForStream().createGroup(topic, group);
            log.info(">>>> [集群消费] topic={} group={} 消费者组已就绪", topic, group);
        } catch (Exception e) {
            String msg = rootMessage(e);
            if (msg != null && msg.contains("BUSYGROUP")) {
                log.debug(">>>> [集群消费] topic={} group={} 消费者组已存在", topic, group);
                return;
            }
            if (isNoStreamException(e)) {
                try {
                    // stream 不存在时写入 bootstrap 记录后再建组，避免启动时无 key 导致建组失败
                    redisTemplate.opsForStream().add(
                            StreamRecords.newRecord()
                                    .in(topic)
                                    .ofMap(Map.of("__bootstrap__", String.valueOf(System.currentTimeMillis()))));
                    redisTemplate.opsForStream().createGroup(topic, group);
                    log.info(">>>> [集群消费] topic={} group={} bootstrap 后消费者组已就绪", topic, group);
                    return;
                } catch (Exception retryEx) {
                    log.warn(">>>> [集群消费] topic={} group={} bootstrap 创建消费者组失败: {}",
                            topic, group, rootMessage(retryEx));
                    return;
                }
            }
            log.warn(">>>> [集群消费] topic={} group={} 初始化消费者组失败: {}",
                    topic, group, msg);
        }
    }

    private boolean isNoGroupException(Exception e) {
        String msg = rootMessage(e);
        return msg != null && msg.contains("NOGROUP");
    }

    private boolean isNoStreamException(Exception e) {
        String msg = rootMessage(e);
        if (msg == null) {
            return false;
        }
        String lower = msg.toLowerCase();
        return lower.contains("no such key") || lower.contains("nokey");
    }

    private String rootMessage(Throwable t) {
        Throwable cur = t;
        while (cur != null && cur.getCause() != null && cur.getCause() != cur) {
            cur = cur.getCause();
        }
        return cur == null ? null : cur.getMessage();
    }

    private String getLocalIp() {
        try {
            return InetAddress.getLocalHost().getHostAddress();
        } catch (Exception e) {
            return "unknown-ip";
        }
    }

    @Override
    public void destroy() {
        isRunning = false;
        for (Thread thread : pollerThreads) {
            thread.interrupt();
        }
    }

    /**
     * 注册 RedisStreamProducer Bean，供业务侧注入使用
     */
    @Bean
    public RedisStreamProducer redisStreamProducer(StringRedisTemplate stringRedisTemplate) {
        return new RedisStreamProducer(stringRedisTemplate);
    }
}