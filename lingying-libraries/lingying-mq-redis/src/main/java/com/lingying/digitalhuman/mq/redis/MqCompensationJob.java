package com.lingying.digitalhuman.mq.redis;

import com.lingying.digitalhuman.common.constants.LockKeyConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.data.redis.connection.stream.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.ArrayList;

import org.springframework.context.ApplicationContext;
import org.springframework.util.ReflectionUtils;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Set;

import com.lingying.digitalhuman.core.mq.MqListener;
import com.lingying.digitalhuman.core.mq.MqProducer;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.redisson.api.RAtomicLong;

import java.util.concurrent.TimeUnit;

import org.springframework.data.domain.Range;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.net.InetAddress;
import java.util.UUID;

/**
 * Redis Stream 死信接管补偿任务
 */
@Slf4j
@Component
@EnableScheduling
@RequiredArgsConstructor
public class MqCompensationJob implements SmartInitializingSingleton {

    private final StringRedisTemplate redisTemplate;
    private final ApplicationContext applicationContext;
    private final MqProducer mqProducer; // 注入统一的生产者
    private final RedissonClient redissonClient; // 注入 Redisson 客户端用于分布式锁

    // 我们在这个节点上的名字（集群唯一）
    private final String claimerName = buildClaimerName();

    // 用于缓存所有扫描到的 Topic 和 Group
    private final Set<StreamInfo> streamInfos = new HashSet<>();

    private static final String RETRY_COUNTER_KEY_PREFIX = "lingying:mq:compensate:retry:";

    /**
     * 判定 pending 可接管的最小空闲分钟数。
     */
    @Value("${mq.compensation.min-idle-minutes:10}")
    private int minIdleMinutes;

    /**
     * 自动重投最大次数（超过后 ACK 原消息并停止自动重投）。
     */
    @Value("${mq.compensation.max-requeue-attempts:3}")
    private long maxRequeueAttempts;

    /**
     * 重投计数器 TTL（小时）。
     */
    @Value("${mq.compensation.requeue-counter-ttl-hours:48}")
    private long requeueCounterTtlHours;

    // Java 14+ 引入的 record，用于简洁地定义数据载体
    private record StreamInfo(String topic, String group) {
    }

    /**
     * 实现 SmartInitializingSingleton 接口。
     * 保证在所有单例 Bean 初始化完成后再执行扫描，彻底避免 Circular Reference (循环依赖) 报错。
     */
    @Override
    public void afterSingletonsInstantiated() {
        log.info(">>>> [集群补偿] 当前节点 claimerName={}", claimerName);
        String[] beanNames = applicationContext.getBeanNamesForType(Object.class);
        for (String beanName : beanNames) {
            Object bean = applicationContext.getBean(beanName);
            Method[] methods = ReflectionUtils.getAllDeclaredMethods(bean.getClass());
            for (Method method : methods) {
                if (method.isAnnotationPresent(MqListener.class)) {
                    MqListener anno = method.getAnnotation(MqListener.class);
                    streamInfos.add(new StreamInfo(anno.topic(), anno.group()));
                }
            }
        }
        log.info(">>>> [集群补偿] 初始化完毕，共发现 {} 个需要监控的 Stream 队列", streamInfos.size());
    }

    /**
     * 每隔 3 分钟执行一次，扫描并接管所有监听队列的死信
     */
    @Scheduled(fixedRate = 180000)
    public void claimPendingMessages() {
        if (streamInfos.isEmpty()) {
            return;
        }

        // 定义分布式锁的 Key
        String lockKey = LockKeyConstants.MQ_COMPENSATION_JOB;
        RLock lock = redissonClient.getLock(lockKey);

        try {
            // 尝试获取锁，等待 0 秒（拿不到立刻返回 false），不设置强制释放时间（触发 watchdog 自动续期）
            if (lock.tryLock(0, -1, TimeUnit.MILLISECONDS)) {
                log.info(">>>> [集群补偿] 当前节点成功获取分布式锁，开始扫描死信...");
                for (StreamInfo info : streamInfos) {
                    processStream(info.topic(), info.group());
                }
            } else {
                // 没有抢到锁的节点，静默跳过本次执行
                log.debug(">>>> [集群补偿] 其他节点正在执行补偿任务，当前节点跳过");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error(">>>> [集群补偿] 获取分布式锁被中断", e);
        } finally {
            // 确保只有持有锁的当前线程才能释放锁
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    /**
     * 独立处理单个 Stream 的死信补偿逻辑
     */
    private void processStream(String topic, String group) {
        try {
            int ackedWithoutRequeue = 0;
            int requeuedCount = 0;
            int skippedByRetryLimit = 0;
            // 业务定义：超过 minIdleMinutes 没 ACK 的消息，认为是死信
            Duration minIdleTime = Duration.ofMinutes(Math.max(1, minIdleMinutes));

            // 1. 获取整个消费者组的 PEL (Pending Entries List)
            PendingMessages pendingMessages = redisTemplate.opsForStream().pending(
                    topic,
                    group,
                    Range.unbounded(),
                    100L // 每次最多处理 100 条防止内存溢出
            );

            // 2. 筛选出空闲时间超过 minIdleTime 的死信 ID
            List<RecordId> idsToClaim = new ArrayList<>();
            if (pendingMessages != null) {
                for (PendingMessage message : pendingMessages) {
                    if (message.getElapsedTimeSinceLastDelivery().compareTo(minIdleTime) >= 0) {
                        idsToClaim.add(message.getId());
                    }
                }
            }

            // 3. 使用 XCLAIM 将这部分真正的死信所有权转移给当前节点 (claimerName)
            if (!idsToClaim.isEmpty()) {
                log.info(">>>> [集群补偿] Topic [{}] Group [{}] 将接管 {} 条 idle>={}m 的 pending",
                        topic, group, idsToClaim.size(), minIdleTime.toMinutes());
                redisTemplate.opsForStream().claim(
                        topic,
                        group,
                        claimerName,
                        minIdleTime,
                        idsToClaim.toArray(new RecordId[0])
                );
            }

            // 4. 读取当前节点名下所有的待确认消息（包含刚才 Claim 过来的，以及之前遗留下来的）
            List<ObjectRecord<String, String>> claimedRecords = redisTemplate.opsForStream().read(
                    String.class,
                    Consumer.from(group, claimerName),
                    StreamReadOptions.empty().count(100),
                    org.springframework.data.redis.connection.stream.StreamOffset.create(topic, org.springframework.data.redis.connection.stream.ReadOffset.from("0-0"))
            );

            // 5. 重新投递并 ACK
            if (claimedRecords != null && !claimedRecords.isEmpty()) {
                log.warn(">>>> [集群补偿] Topic [{}] 发现 {} 条宕机死信，正在重新投递...", topic, claimedRecords.size());
                for (ObjectRecord<String, String> record : claimedRecords) {
                    String payload = record.getValue();
                    String payloadHash = payloadHash(payload);
                    String retryCounterKey = RETRY_COUNTER_KEY_PREFIX + topic + ":" + group + ":" + payloadHash;
                    RAtomicLong counter = redissonClient.getAtomicLong(retryCounterKey);
                    long attempts = counter.incrementAndGet();
                    counter.expire(Duration.ofHours(Math.max(1, requeueCounterTtlHours)));

                    if (attempts > Math.max(1, maxRequeueAttempts)) {
                        // 达到上限后不再自动重投，避免无限循环；ACK 掉当前 pending。
                        redisTemplate.opsForStream().acknowledge(topic, group, record.getId());
                        ackedWithoutRequeue++;
                        skippedByRetryLimit++;
                        log.error(">>>> [集群补偿] Topic [{}] Group [{}] recordId={} 自动重投超限 attempts={}/{}，已停止自动重投并ACK，等待业务补偿/用户重试",
                                topic, group, record.getId().getValue(), attempts, maxRequeueAttempts);
                        continue;
                    }

                    // 重新投递到队列尾部让存活的消费者去抢
                    mqProducer.send(topic, payload);
                    // 投递成功后，ACK 掉当前处于 claimerName 名下的死信
                    redisTemplate.opsForStream().acknowledge(topic, group, record.getId());
                    ackedWithoutRequeue++;
                    requeuedCount++;
                    log.warn(">>>> [集群补偿] Topic [{}] Group [{}] recordId={} 已重投 attempt={}/{} payloadHash={}",
                            topic, group, record.getId().getValue(), attempts, maxRequeueAttempts, payloadHash);
                }
                log.info(">>>> [集群补偿] Summary claimer={} topic={} group={} claimed={} requeued={} acked={} retryLimited={}",
                        claimerName, topic, group, claimedRecords.size(), requeuedCount, ackedWithoutRequeue, skippedByRetryLimit);
            }

        } catch (Exception e) {
            // 优雅处理 NOGROUP 异常。队列或组尚未建立时这是正常的，不该打印 Error 堆栈。
            if (e.getMessage() != null && e.getMessage().contains("NOGROUP")) {
                log.debug(">>>> [集群补偿] 消费者组 [{}] 或 Stream [{}] 尚未初始化，跳过本次补偿", group, topic);
            } else {
                log.error(">>>> [集群补偿] 扫描 PEL 失败, Topic: {}, Group: {}", topic, group, e);
            }
        }
    }

    private String payloadHash(String payload) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(String.valueOf(payload).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (Exception e) {
            // SHA-256 理论上不会失败；兜底避免中断补偿流程
            return Integer.toHexString(String.valueOf(payload).hashCode());
        }
    }

    private String buildClaimerName() {
        try {
            String host = InetAddress.getLocalHost().getHostAddress();
            return "compensation-worker-" + host + "-" + UUID.randomUUID().toString().substring(0, 6);
        } catch (Exception e) {
            return "compensation-worker-" + UUID.randomUUID().toString().substring(0, 6);
        }
    }
}