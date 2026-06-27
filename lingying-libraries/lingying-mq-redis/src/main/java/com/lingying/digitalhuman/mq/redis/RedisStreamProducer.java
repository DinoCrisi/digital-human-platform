package com.lingying.digitalhuman.mq.redis;
import com.lingying.digitalhuman.core.mq.MqProducer;
import org.springframework.data.redis.connection.stream.ObjectRecord;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Redis Stream 生产者实现
 * 负责将业务对象转换为 Redis 的 ObjectRecord 并推送到 Stream
 */
public class RedisStreamProducer implements MqProducer {

    private final StringRedisTemplate redisTemplate;

    public RedisStreamProducer(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public <T> void send(String topic, T data) {
        ObjectRecord<String, T> record = StreamRecords.newRecord()
                .in(topic)
                .ofObject(data);
        this.redisTemplate.opsForStream().add(record);
    }
}