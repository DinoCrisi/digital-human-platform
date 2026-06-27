package com.lingying.digitalhuman.schedule.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

@Slf4j
@Configuration
public class ThreadPoolConfig {

    /**
     * MQ 专用的消费者线程池
     */
    @Bean(name = "mqConsumerExecutor")
    public Executor mqConsumerExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();

        // 1. 核心线程数：考虑到有视频渲染等 IO/外部 API 密集型任务，可以适当调大
        int corePoolSize = Runtime.getRuntime().availableProcessors() * 2;
        executor.setCorePoolSize(corePoolSize);

        // 2. 最大线程数
        executor.setMaxPoolSize(corePoolSize * 2);

        // 3. 队列容量：缓冲队列。不要设置太大（防止内存溢出和消息积压太久断电丢失）
        executor.setQueueCapacity(500);

        // 4. 线程活跃时间（秒）
        executor.setKeepAliveSeconds(60);

        // 5. 线程名称前缀，极其重要！排查日志时一看就知道是 MQ 线程
        executor.setThreadNamePrefix("mq-consumer-");

        // 6. 拒绝策略：CallerRunsPolicy
        // 当线程池和队列都满了，交由调用者所在线程（即 Redis 的轮询拉取线程）来执行任务。
        // 这是一种天然的“背压（Backpressure）”机制，能让拉取线程慢下来，不再继续去 Redis 拉取新消息。
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());

        // 7. 优雅停机：等待所有任务结束后再关闭线程池
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(60);

        executor.initialize();
        log.info(">>>> MQ 消费者专用线程池 [mqConsumerExecutor] 初始化完成");
        return executor;
    }

    /**
     * 销售创作台空镜生视频专用线程池，避免占用 ForkJoin commonPool 并与 MQ 消费相互影响。
     */
    @Bean(name = "salesBrollExecutor")
    public Executor salesBrollExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        int corePoolSize = Math.max(4, Runtime.getRuntime().availableProcessors());
        executor.setCorePoolSize(corePoolSize);
        executor.setMaxPoolSize(corePoolSize * 2);
        executor.setQueueCapacity(200);
        executor.setKeepAliveSeconds(60);
        executor.setThreadNamePrefix("sales-broll-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(60);
        executor.initialize();
        log.info(">>>> 销售创作空镜专用线程池 [salesBrollExecutor] 初始化完成");
        return executor;
    }

    /**
     * 数字人轮询专用线程池：仅用于火山图生视频轮询（IO 密集，大部分时间在 sleep）。
     * 与 mqConsumerExecutor 隔离，避免长时间轮询卡住其他 MQ 消费。
     */
    @Bean(name = "dhPollExecutor")
    public Executor dhPollExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        int corePoolSize = Math.max(2, Runtime.getRuntime().availableProcessors());
        executor.setCorePoolSize(corePoolSize);
        executor.setMaxPoolSize(corePoolSize * 2);
        executor.setQueueCapacity(50);
        executor.setKeepAliveSeconds(60);
        executor.setThreadNamePrefix("dh-poll-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        // 不等待轮询任务优雅停机（轮询可能持续数分钟）
        executor.setWaitForTasksToCompleteOnShutdown(false);
        executor.setAwaitTerminationSeconds(5);
        executor.initialize();
        log.info(">>>> 数字人轮询专用线程池 [dhPollExecutor] 初始化完成");
        return executor;
    }
}