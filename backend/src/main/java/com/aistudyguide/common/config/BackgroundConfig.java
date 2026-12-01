package com.aistudyguide.common.config;

import java.util.Map;
import org.slf4j.MDC;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.TaskDecorator;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * Background processing: file extraction (vision calls, can be slow) and embedding creation run on separate, bounded
 * thread pools, so upload requests return immediately (202). Work rejected because a queue is full stays PENDING in the
 * DB and is picked up again by the scheduled job.
 */
@Configuration
@EnableScheduling
public class BackgroundConfig {

    /** Carries the caller's log context (requestId) to the worker thread, so one request can be followed in the logs. */
    static final TaskDecorator MDC_TASKS = task -> {
        Map<String, String> context = MDC.getCopyOfContextMap();
        return () -> {
            if (context != null) {
                MDC.setContextMap(context);
            }
            try {
                task.run();
            } finally {
                MDC.clear();
            }
        };
    };

    @Bean(name = "chatExecutor", destroyMethod = "shutdown")
    public ThreadPoolTaskExecutor chatExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(3);
        executor.setMaxPoolSize(3);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("chat-");
        executor.setWaitForTasksToCompleteOnShutdown(false);
        executor.setTaskDecorator(MDC_TASKS);
        executor.initialize();
        return executor;
    }

    @Bean(name = "extractionExecutor", destroyMethod = "shutdown")
    public ThreadPoolTaskExecutor extractionExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(200);
        executor.setThreadNamePrefix("extract-");
        executor.setWaitForTasksToCompleteOnShutdown(false);
        executor.setTaskDecorator(MDC_TASKS);
        executor.initialize();
        return executor;
    }

    /** Admin documents. Each waiting job holds its file (up to 50 MB) in memory, so the queue is small. */
    @Bean(name = "libraryExecutor", destroyMethod = "shutdown")
    public ThreadPoolTaskExecutor libraryExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(3);
        executor.setThreadNamePrefix("library-");
        executor.setTaskDecorator(MDC_TASKS);
        executor.initialize();
        return executor;
    }

    /** Knowledge graph jobs run one at a time and can take many minutes. They only hold document ids while waiting. */
    @Bean(name = "knowledgeExecutor", destroyMethod = "shutdown")
    public ThreadPoolTaskExecutor knowledgeExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("knowledge-");
        executor.setTaskDecorator(MDC_TASKS);
        executor.initialize();
        return executor;
    }

    @Bean(name = "embeddingExecutor", destroyMethod = "shutdown")
    public ThreadPoolTaskExecutor embeddingExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(10);
        executor.setThreadNamePrefix("embed-");
        executor.setTaskDecorator(MDC_TASKS);
        executor.initialize();
        return executor;
    }
}
