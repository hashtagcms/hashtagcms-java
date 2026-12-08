package org.hashtagcms.support.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.interceptor.CacheErrorHandler;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Treats a cache that fails (for example Redis down or unreachable) as a cache miss instead of an
 * error: reads go to the database, writes and evictions are skipped. The site keeps working
 * without its cache, as the PHP edition's pages do when the cache store is down.
 *
 * <p>Logs one warning a minute at most, so an outage does not flood the log.</p>
 */
public class ForgivingCacheErrorHandler implements CacheErrorHandler {

    private static final Logger log = LoggerFactory.getLogger(ForgivingCacheErrorHandler.class);
    private static final long LOG_EVERY_MS = 60_000;

    private final AtomicLong lastLogged = new AtomicLong();

    @Override
    public void handleCacheGetError(RuntimeException exception, Cache cache, Object key) {
        warn("read from", cache, exception);
    }

    @Override
    public void handleCachePutError(RuntimeException exception, Cache cache, Object key, Object value) {
        warn("write to", cache, exception);
    }

    @Override
    public void handleCacheEvictError(RuntimeException exception, Cache cache, Object key) {
        warn("evict from", cache, exception);
    }

    @Override
    public void handleCacheClearError(RuntimeException exception, Cache cache) {
        warn("clear", cache, exception);
    }

    private void warn(String action, Cache cache, RuntimeException exception) {
        long now = System.currentTimeMillis();
        long last = lastLogged.get();
        if (now - last >= LOG_EVERY_MS && lastLogged.compareAndSet(last, now)) {
            log.warn("Cache unavailable: could not {} cache '{}' ({}). Serving without the cache until it is back "
                            + "(this warning repeats at most once a minute).",
                    action, cache == null ? "?" : cache.getName(), rootMessage(exception));
        }
    }

    private static String rootMessage(Throwable t) {
        Throwable root = t;
        while (root.getCause() != null && root.getCause() != root) root = root.getCause();
        String message = root.getMessage();
        return message == null ? root.getClass().getSimpleName() : message;
    }
}
