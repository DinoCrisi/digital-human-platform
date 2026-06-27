package com.lingying.digitalhuman.web.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

/**
 * 异步任务线程池（文案润色流式推送等）
 */
@Configuration
public class AsyncExecutorConfig {

    @Bean(name = "copyPolishExecutor")
    public Executor copyPolishExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(16);
        executor.setQueueCapacity(200);
        executor.setThreadNamePrefix("copy-polish-");
        executor.initialize();
        return executor;
    }
}
