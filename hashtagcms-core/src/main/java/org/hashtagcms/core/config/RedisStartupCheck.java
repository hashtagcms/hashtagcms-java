package org.hashtagcms.core.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.stereotype.Component;

/**
 * With Redis switched on ({@code htcms.redis.enabled=true}), checks once at startup that Redis
 * answers, and logs a clear error naming the host and port when it does not. The app still starts:
 * pages are then served without the cache, and Redis-queued background jobs wait until it is back.
 */
@Component
class RedisStartupCheck {

    private static final Logger log = LoggerFactory.getLogger(RedisStartupCheck.class);

    private final ObjectProvider<RedisConnectionFactory> factory;
    private final Environment env;

    RedisStartupCheck(ObjectProvider<RedisConnectionFactory> factory, Environment env) {
        this.factory = factory;
        this.env = env;
    }

    @EventListener(ApplicationReadyEvent.class)
    void check() {
        RedisConnectionFactory redis = factory.getIfAvailable();
        if (redis == null) {
            return; // Redis is off (the default): nothing to check.
        }
        String where = env.getProperty("spring.data.redis.host", "localhost") + ":"
                + env.getProperty("spring.data.redis.port", "6379");
        try (RedisConnection connection = redis.getConnection()) {
            connection.ping();
            log.info("Redis is reachable at {}", where);
        } catch (RuntimeException e) {
            Throwable root = e;
            while (root.getCause() != null && root.getCause() != root) root = root.getCause();
            boolean redisJobs = "redis".equalsIgnoreCase(env.getProperty("htcms.jobs.driver", "database").trim());
            log.error("Redis is switched on (htcms.redis.enabled / REDIS_ENABLED=true) but cannot be reached at {}: {}. "
                            + "Pages are served without the cache until it is back{}. Start Redis, fix "
                            + "SPRING_DATA_REDIS_HOST / SPRING_DATA_REDIS_PORT, or set REDIS_ENABLED=false.",
                    where, root.getMessage(),
                    redisJobs ? ", and background jobs (htcms.jobs.driver=redis) wait in the queue" : "");
        }
    }
}
