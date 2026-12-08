package org.hashtagcms.support.httpclient;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** SSRF guard for Service module calls (audit v7). */
class ServiceUrlGuardTest {

    @Test
    void cloudMetadataAndLinkLocalAreAlwaysRefused() {
        ServiceUrlGuard guard = new ServiceUrlGuard();
        assertThat(guard.refusal("http://169.254.169.254/latest/meta-data/")).isNotNull();
        assertThat(guard.refusal("http://[fe80::1]/x")).isNotNull();
        assertThat(guard.refusal("http://[::ffff:169.254.169.254]/x")).isNotNull();
        assertThat(guard.refusal("http://metadata.google.internal/computeMetadata/v1/")).isNotNull();
        assertThat(guard.refusal("http://0.0.0.0:8080/")).isNotNull();
        assertThat(guard.refusal("file:///etc/passwd")).isNotNull();
        assertThat(guard.refusal("gopher://127.0.0.1/")).isNotNull();
        assertThatThrownBy(() -> guard.check("http://169.254.169.254/")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void loopbackAndPrivateNetworksAreAllowedUnlessBlocked() {
        ServiceUrlGuard guard = new ServiceUrlGuard();
        assertThat(guard.refusal("http://127.0.0.1:8080/api/hashtagcms/public/sites/v1/load-data")).isNull();
        assertThat(guard.refusal("http://10.1.2.3/x")).isNull();
        guard.setBlockPrivate(true);
        assertThat(guard.refusal("http://127.0.0.1:8080/x")).isNotNull();
        assertThat(guard.refusal("http://10.1.2.3/x")).isNotNull();
        assertThat(guard.refusal("http://192.168.1.10/x")).isNotNull();
        assertThat(guard.refusal("http://100.64.0.1/x")).isNotNull();
        assertThat(guard.refusal("http://[fd12::1]/x")).isNotNull();
        assertThat(guard.refusal("http://8.8.8.8/x")).isNull();
    }

    @Test
    void allowedHostsLimitWhichHostsMayBeCalled() {
        ServiceUrlGuard guard = new ServiceUrlGuard();
        guard.setAllowedHosts(List.of("api.example.com", "*.catalog.example.com"));
        assertThat(guard.refusal("https://api.example.com/x")).isNull();
        assertThat(guard.refusal("https://eu.catalog.example.com/x")).isNull();
        assertThat(guard.refusal("https://evil.example.org/x")).isNotNull();
        assertThat(guard.refusal("https://catalog.example.com.evil.org/x")).isNotNull();
    }
}
