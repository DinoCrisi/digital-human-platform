package com.lingying.digitalhuman.idempotent;

import org.redisson.api.RedissonClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 幂等性模块自动配置类
 */
@Configuration
@ConditionalOnClass(RedissonClient.class) // 仅当 classpath 中存在 RedissonClient 时才生效
@EnableConfigurationProperties(IdempotentProperties.class)
public class IdempotentAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean(RedissonClient.class) // 确保 Spring 容器中已经有了 RedissonClient
    public IdempotentAspect idempotentAspect(RedissonClient redissonClient,
                                             IdempotentProperties properties) {
        return new IdempotentAspect(redissonClient, properties);
    }
}