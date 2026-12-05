package org.hashtagcms.support.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

/** X-Forwarded-For is believed only from a caller that sends the internal key. */
class InternalKeyTest {

    private static MockHttpServletRequest request(String key, String forwardedFor) {
        MockHttpServletRequest r = new MockHttpServletRequest();
        r.setRemoteAddr("10.0.0.5");
        if (key != null) r.addHeader(InternalKey.HEADER, key);
        if (forwardedFor != null) r.addHeader(InternalKey.FORWARDED_FOR, forwardedFor);
        return r;
    }

    @Test
    void theKeyMustMatch() {
        assertThat(InternalKey.matches(request("secret", null), "secret")).isTrue();
        assertThat(InternalKey.matches(request("wrong", null), "secret")).isFalse();
        assertThat(InternalKey.matches(request(null, null), "secret")).isFalse();
        assertThat(InternalKey.matches(request("", null), "")).isFalse();
        assertThat(InternalKey.matches(request("x", null), null)).isFalse();
    }

    @Test
    void theForwardedIpIsUsedOnlyWithTheKey() {
        assertThat(InternalKey.clientIp(request("secret", "203.0.113.7, 10.0.0.1"), "secret")).isEqualTo("203.0.113.7");
        assertThat(InternalKey.clientIp(request(null, "203.0.113.7"), "secret")).isEqualTo("10.0.0.5");
        assertThat(InternalKey.clientIp(request("wrong", "203.0.113.7"), "secret")).isEqualTo("10.0.0.5");
        assertThat(InternalKey.clientIp(request("secret", null), "secret")).isEqualTo("10.0.0.5");
        assertThat(InternalKey.clientIp(request("secret", "203.0.113.7"), "")).isEqualTo("10.0.0.5");
    }
}
