package org.hashtagcms.frontend.remote;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Copies expire after their lifetime; the switch and a zero lifetime keep nothing. */
class FrontendCacheTest {

    private final AtomicLong now = new AtomicLong(1_000_000);

    @SuppressWarnings("unchecked")
    private FrontendCache cache(boolean enabled) {
        ObjectProvider<CacheManager> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(new ConcurrentMapCacheManager());
        return new FrontendCache(provider, enabled, now::get);
    }

    @Test
    void aCopyLastsItsLifetime() {
        FrontendCache c = cache(true);
        c.put(FrontendCache.DATA, "k", "{\"a\":1}", Duration.ofMinutes(30));
        assertThat(c.get(FrontendCache.DATA, "k")).isEqualTo("{\"a\":1}");
        now.addAndGet(Duration.ofMinutes(29).toMillis());
        assertThat(c.get(FrontendCache.DATA, "k")).isEqualTo("{\"a\":1}");
        now.addAndGet(Duration.ofMinutes(2).toMillis());
        assertThat(c.get(FrontendCache.DATA, "k")).isNull();
    }

    @Test
    void clearForgetsBothCaches() {
        FrontendCache c = cache(true);
        c.put(FrontendCache.DATA, "k", "1", Duration.ofMinutes(5));
        c.put(FrontendCache.CONFIG, "k", "2", Duration.ofMinutes(5));
        c.clear();
        assertThat(c.get(FrontendCache.DATA, "k")).isNull();
        assertThat(c.get(FrontendCache.CONFIG, "k")).isNull();
    }

    @Test
    void offOrAZeroLifetimeKeepsNothing() {
        FrontendCache off = cache(false);
        off.put(FrontendCache.DATA, "k", "1", Duration.ofMinutes(5));
        assertThat(off.get(FrontendCache.DATA, "k")).isNull();
        FrontendCache on = cache(true);
        on.put(FrontendCache.DATA, "k", "1", Duration.ZERO);
        assertThat(on.get(FrontendCache.DATA, "k")).isNull();
    }
}
