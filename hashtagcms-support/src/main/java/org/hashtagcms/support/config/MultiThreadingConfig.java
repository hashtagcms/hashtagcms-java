package org.hashtagcms.support.config;

import org.hashtagcms.support.concurrent.BoundedVirtualExecutor;
import org.hashtagcms.support.concurrent.ContextPropagation;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The shared executor that loads page modules in parallel (and other short parallel work
 * the caller waits for).
 *
 * <ul>
 *   <li>{@code htcms.executor.virtual} (default: {@code spring.threads.virtual.enabled},
 *       which HashtagCMS turns on): one virtual thread per task; {@code false} goes back to
 *       a fixed pool of platform threads.</li>
 *   <li>{@code htcms.executor.threads} (default 8): how many tasks run at once (the pool
 *       size for platform threads, the concurrency limit for virtual threads), so a burst
 *       of modules cannot drain the database connection pool.</li>
 * </ul>
 *
 * <p>Every task runs with the submitter's request, locale and security context
 * ({@link ContextPropagation}), so the admin's current site and language are the same
 * inside a task as in the request that started it.</p>
 */
@Configuration
public class MultiThreadingConfig {

    @Value("${htcms.executor.threads:8}")
    private int threadPoolSize;

    @Value("${htcms.executor.virtual:${spring.threads.virtual.enabled:true}}")
    private boolean virtual;

    @Bean(destroyMethod = "shutdown")
    public ExecutorService executorService() {
        int size = Math.max(1, threadPoolSize);
        ExecutorService service = virtual
                ? new BoundedVirtualExecutor("htcms-task-", size)
                : Executors.newFixedThreadPool(size);
        return ContextPropagation.wrap(service);
    }
}
