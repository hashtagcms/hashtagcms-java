package org.hashtagcms.core.config;

import com.github.benmanes.caffeine.cache.Cache;
import org.junit.jupiter.api.Test;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.mock.env.MockEnvironment;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/** PHP's caches expire; Java's in-memory cache now does too, and has a size limit. */
class CacheLimitsConfigTest {

    @Test
    void ttlsFollowTheSettings() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("htcms.api.cache.load-data-ttl", "600")
                .withProperty("htcms.api.cache.load-config-ttl", "0")
                .withProperty("htcms.frontend.data.data-cache-ttl", "15m");
        assertThat(CacheLimitsConfig.ttl(env, "LOAD_DATA")).isEqualTo(Duration.ofSeconds(600));
        assertThat(CacheLimitsConfig.ttl(env, "LOAD_DATA_MODULE_CACHE")).isEqualTo(Duration.ofSeconds(600));
        assertThat(CacheLimitsConfig.ttl(env, "SITE_CONFIG_CACHE")).isZero();
        assertThat(CacheLimitsConfig.ttl(env, "HTCMS_FRONTEND_DATA")).isEqualTo(Duration.ofMinutes(15));
        assertThat(CacheLimitsConfig.ttl(env, "HTCMS_FRONTEND_CONFIG")).isEqualTo(Duration.ofMinutes(60));
        assertThat(CacheLimitsConfig.ttl(env, "JPA_REPOSITORY")).isEqualTo(Duration.ofHours(4));
    }

    @Test
    void caffeineCachesGetTheirLimits() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("htcms.cache.max-entries", "3")
                .withProperty("htcms.api.cache.load-data-ttl", "600");
        CaffeineCacheManager manager = new CaffeineCacheManager();
        new CacheLimitsConfig().hashtagCmsCaffeineLimits(env).customize(manager);

        @SuppressWarnings("unchecked")
        Cache<Object, Object> page = (Cache<Object, Object>) manager.getCache("LOAD_DATA").getNativeCache();
        assertThat(page.policy().expireAfterWrite()).hasValueSatisfying(p -> assertThat(p.getExpiresAfter()).isEqualTo(Duration.ofSeconds(600)));
        assertThat(page.policy().eviction()).hasValueSatisfying(e -> assertThat(e.getMaximum()).isEqualTo(3));

        @SuppressWarnings("unchecked")
        Cache<Object, Object> other = (Cache<Object, Object>) manager.getCache("JPA_REPOSITORY").getNativeCache();
        assertThat(other.policy().expireAfterWrite()).hasValueSatisfying(p -> assertThat(p.getExpiresAfter()).isEqualTo(Duration.ofHours(4)));
        for (int i = 0; i < 50; i++) {
            other.put("k" + i, i);
        }
        other.cleanUp();
        assertThat(other.estimatedSize()).isLessThanOrEqualTo(3);
    }
}
