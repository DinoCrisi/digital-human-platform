package com.lingying.digitalhuman.tmpfeaturelimit;

import com.lingying.digitalhuman.taskqueue.TaskQueueProperties;
import com.lingying.digitalhuman.taskqueue.TaskQueueService;
import com.lingying.digitalhuman.taskqueue.TaskResourceHandler;
import com.lingying.digitalhuman.taskqueue.SysTaskQueueMapper;
import com.lingying.digitalhuman.tmpfeaturelimit.mapper.TmpUserFeatureLimitMapper;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import java.time.Clock;

@Configuration
@ConditionalOnClass(TmpFeatureLimit.class)
@EnableConfigurationProperties({TmpFeatureLimitProperties.class, TaskQueueProperties.class})
public class TmpFeatureLimitAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public Clock tmpFeatureLimitClock() {
        return Clock.systemUTC();
    }

    @Bean
    @ConditionalOnMissingBean(TmpFeatureLimitOperations.class)
    public TmpFeatureLimitOperations tmpFeatureLimitOperations(
            TmpFeatureLimitProperties properties,
            TmpUserFeatureLimitMapper mapper
    ) {
        return new DefaultTmpFeatureLimitOperations(properties, mapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public TmpFeatureLimitBypassTokenService tmpFeatureLimitBypassTokenService(
            TmpFeatureLimitProperties properties,
            Clock clock
    ) {
        return new TmpFeatureLimitBypassTokenService(properties, clock);
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean(TmpFeatureLimitUserIdProvider.class)
    public TmpFeatureLimitAspect tmpFeatureLimitAspect(
            TmpFeatureLimitProperties properties,
            TmpFeatureLimitOperations operations,
            TmpFeatureLimitUserIdProvider userIdProvider,
            TmpFeatureLimitBypassTokenService bypassTokenService
    ) {
        return new TmpFeatureLimitAspect(properties, operations, userIdProvider, bypassTokenService);
    }

    /**
     * 唯一 TaskResourceHandler 注册点（试用次数）。避免与 @Component 扫描产生重复 Bean。
     */
    @Bean(name = "taskResourceHandler")
    @Primary
    @ConditionalOnMissingBean(TaskResourceHandler.class)
    @ConditionalOnProperty(name = "lingying.task-queue.resource-type", havingValue = "TRIAL_COUNT", matchIfMissing = true)
    public TaskResourceHandler taskResourceHandler(TmpFeatureLimitOperations operations) {
        return new TrialCountTaskResourceHandler(operations);
    }

    /**
     * 与 taskResourceHandler 同配置类注册；勿对同类 @Bean 使用 @ConditionalOnBean（Spring 无法看见兄弟 Bean）。
     */
    @Bean
    @ConditionalOnMissingBean(TaskQueueService.class)
    @ConditionalOnProperty(name = "lingying.task-queue.resource-type", havingValue = "TRIAL_COUNT", matchIfMissing = true)
    public TaskQueueService taskQueueService(
            SysTaskQueueMapper taskQueueMapper,
            @Qualifier("taskResourceHandler") TaskResourceHandler resourceHandler,
            RedissonClient redissonClient
    ) {
        return new TaskQueueService(taskQueueMapper, resourceHandler, redissonClient);
    }
}

