package com.lingying.digitalhuman.mq.redis;

import com.lingying.digitalhuman.core.mq.MqAck;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Redis Stream 的手动确认实现
 */
@RequiredArgsConstructor
public class RedisStreamAck implements MqAck {

    private final StringRedisTemplate redisTemplate;
    private final String streamKey;
    private final String group;
    private final RecordId recordId;

    @Override
    public void acknowledge() {
        // 执行 Redis Stream 的确认命令
        redisTemplate.opsForStream().acknowledge(streamKey, group, recordId);
    }
}