package com.aistudyguide.common;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * Xử lý nền: trích xuất tệp (gọi vision, có thể chậm) và tạo embedding chạy trên thread pool riêng, có giới hạn,
 * để request upload trả về ngay (202). Việc bị từ chối do hàng đợi đầy vẫn nằm ở trạng thái PENDING trong DB và được
 * job định kỳ nhận lại.
 */
@Configuration
@EnableScheduling
public class BackgroundConfig {

    @Bean(name = "chatExecutor", destroyMethod = "shutdown")
    public ThreadPoolTaskExecutor chatExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(3);
        executor.setMaxPoolSize(3);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("chat-");
        executor.setWaitForTasksToCompleteOnShutdown(false);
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
        executor.initialize();
        return executor;
    }
}
