package org.hashtagcms.frontend.remote;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** The cache-clear endpoint needs the internal key, and does not exist without one. */
class FrontendCacheControllerTest {

    private final FrontendCache cache = mock(FrontendCache.class);

    private static MockHttpServletRequest withKey(String key) {
        MockHttpServletRequest r = new MockHttpServletRequest("POST", "/cms/cache/clear");
        if (key != null) r.addHeader(ApiClient.INTERNAL_KEY_HEADER, key);
        return r;
    }

    @Test
    void theRightKeyClears() {
        FrontendCacheController c = new FrontendCacheController(cache, "secret");
        assertThat(c.clear(withKey("wrong")).getStatusCode().value()).isEqualTo(403);
        assertThat(c.clear(withKey(null)).getStatusCode().value()).isEqualTo(403);
        verifyNoInteractions(cache);
        assertThat(c.clear(withKey("secret")).getStatusCode().value()).isEqualTo(200);
        verify(cache).clear();
    }

    @Test
    void withoutAKeyItIsNotThere() {
        FrontendCacheController c = new FrontendCacheController(cache, "");
        assertThat(c.clear(withKey("")).getStatusCode().value()).isEqualTo(404);
        verifyNoInteractions(cache);
    }
}
