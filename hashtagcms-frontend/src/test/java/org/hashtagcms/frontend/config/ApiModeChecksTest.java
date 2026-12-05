package org.hashtagcms.frontend.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.diagnostics.FailureAnalyzedException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** api mode needs a site to serve; plain http to another host is only reported. */
class ApiModeChecksTest {

    @Test
    void aSiteOrADomainMapIsRequired() {
        assertThatThrownBy(() -> FrontendAutoConfiguration.checkApiMode("https://api.test/api", "", "", "k"))
                .isInstanceOf(FailureAnalyzedException.class).hasMessageContaining("no site is set");
        FrontendAutoConfiguration.checkApiMode("https://api.test/api", "htcms", "", "k");
        FrontendAutoConfiguration.checkApiMode("https://api.test/api", "", "www.a.test=htcms", "");
    }

    @Test
    void plainHttpIsFlaggedExceptForLocalhost() {
        assertThat(FrontendAutoConfiguration.isPlainHttpToAnotherHost("http://api.test/api")).isTrue();
        assertThat(FrontendAutoConfiguration.isPlainHttpToAnotherHost("HTTP://10.0.0.2:8080/api")).isTrue();
        assertThat(FrontendAutoConfiguration.isPlainHttpToAnotherHost("http://localhost:8080/api")).isFalse();
        assertThat(FrontendAutoConfiguration.isPlainHttpToAnotherHost("http://127.0.0.1/api")).isFalse();
        assertThat(FrontendAutoConfiguration.isPlainHttpToAnotherHost("https://api.test/api")).isFalse();
    }
}
