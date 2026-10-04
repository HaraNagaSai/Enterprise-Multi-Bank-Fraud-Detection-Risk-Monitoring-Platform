package com.bank.frauddetection.agent.config;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
@EnableAsync
public class AgentConfig {

    private static final Logger log = LoggerFactory.getLogger(AgentConfig.class);

    @Value("${agent.thread-pool.size:4}")
    private int poolSize;

    @Value("${agent.thread-pool.queue-capacity:100}")
    private int queueCapacity;

    @Bean(name = "agentTaskExecutor")
    public Executor agentTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(poolSize);
        executor.setMaxPoolSize(poolSize);
        executor.setQueueCapacity(queueCapacity);
        executor.setThreadNamePrefix("agent-");
        executor.setRejectedExecutionHandler((runnable, exec) -> {
            log.warn("AGENT_TASK_DROPPED queueFull=true poolSize={} queueCapacity={}", poolSize, queueCapacity);
        });
        executor.initialize();
        return executor;
    }
}
