package org.hashtagcms.core.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import io.micrometer.context.ContextExecutorService;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Configuration
public class MultiThreadingConfig {

    @Value("${executor.service.thread.size:8}")
    private int threadPoolSize;

    @Bean
    public ExecutorService executorService() {
        ExecutorService service = Executors.newFixedThreadPool(threadPoolSize);
        return ContextExecutorService.wrap(service);
    }
}
