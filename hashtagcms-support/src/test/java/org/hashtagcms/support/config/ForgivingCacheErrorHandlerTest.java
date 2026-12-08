package org.hashtagcms.support.config;

import org.junit.jupiter.api.Test;
import org.springframework.cache.Cache;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.support.SimpleCacheManager;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/** A cache that throws (Redis down) is a miss: the method runs and its answer is returned. */
class ForgivingCacheErrorHandlerTest {

    /** A cache whose store is down: every call fails, as RedisCache does when Redis is unreachable. */
    static class DownCache extends ConcurrentMapCache {
        DownCache() { super("pages"); }
        @Override public ValueWrapper get(Object key) { throw new IllegalStateException("Unable to connect to Redis"); }
        @Override public <T> T get(Object key, Class<T> type) { throw new IllegalStateException("Unable to connect to Redis"); }
        @Override public void put(Object key, Object value) { throw new IllegalStateException("Unable to connect to Redis"); }
        @Override public void evict(Object key) { throw new IllegalStateException("Unable to connect to Redis"); }
    }

    static class Pages {
        final AtomicInteger calls = new AtomicInteger();
        @Cacheable("pages")
        public String page(String id) { calls.incrementAndGet(); return "page " + id; }
        public int calls() { return calls.get(); }
    }

    @Configuration
    @EnableCaching
    static class App {
        @Bean CacheManager cacheManager() {
            SimpleCacheManager m = new SimpleCacheManager();
            m.setCaches(List.<Cache>of(new DownCache()));
            return m;
        }
        @Bean CachingConfigurer cachingConfigurer() { return new SupportAutoConfiguration().hashtagCmsCachingConfigurer(); }
        @Bean Pages pages() { return new Pages(); }
    }

    @Test
    void aFailingCacheServesFromTheMethod() {
        try (var ctx = new AnnotationConfigApplicationContext(App.class)) {
            Pages pages = ctx.getBean(Pages.class);
            assertThat(pages.page("home")).isEqualTo("page home");
            assertThat(pages.page("home")).isEqualTo("page home");
            assertThat(pages.calls()).isEqualTo(2);
        }
    }

    @Test
    void handlerNeverThrows() {
        ForgivingCacheErrorHandler h = new ForgivingCacheErrorHandler();
        RuntimeException e = new IllegalStateException("down", new java.net.ConnectException("Connection refused"));
        Cache c = new ConcurrentMapCache("x");
        h.handleCacheGetError(e, c, "k");
        h.handleCachePutError(e, c, "k", "v");
        h.handleCacheEvictError(e, c, "k");
        h.handleCacheClearError(e, c);
    }
}
