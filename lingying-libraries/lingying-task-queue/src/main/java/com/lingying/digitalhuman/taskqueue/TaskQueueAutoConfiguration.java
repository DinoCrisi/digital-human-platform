package com.lingying.digitalhuman.taskqueue;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * 任务队列模块自动配置类。
 * <p>
 * 在临时功能限制模块之后加载，自动装配 TaskQueueService。
 * </p>
 */
@AutoConfiguration
@AutoConfigureAfter(name = "com.lingying.digitalhuman.tmpfeaturelimit.TmpFeatureLimitAutoConfiguration")
@ConditionalOnClass(TaskQueueService.class)
@ConditionalOnMissingBean(TaskQueueService.class)
@EnableConfigurationProperties(TaskQueueProperties.class)
public class TaskQueueAutoConfiguration {

    /**
     * 创建任务队列服务 Bean。
     * 仅在 TaskResourceHandler、RedissonClient、SysTaskQueueMapper 都就绪时才生效。
     *
     * @param taskQueueMapper  任务队列 Mapper
     * @param resourceHandler  资源处理器
     * @param redissonClient   Redisson 分布式锁客户端
     * @return 任务队列服务实例
     */
    @Bean
    @ConditionalOnBean({TaskResourceHandler.class, org.redisson.api.RedissonClient.class, SysTaskQueueMapper.class})
    public TaskQueueService taskQueueService(SysTaskQueueMapper taskQueueMapper,
                                             @Qualifier("taskResourceHandler") TaskResourceHandler resourceHandler,
                                             org.redisson.api.RedissonClient redissonClient) {
        return new TaskQueueService(taskQueueMapper, resourceHandler, redissonClient);
    }
}
