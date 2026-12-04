package hashtag.cms.frontend.render;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

/** Frontend i18n lookup: locale → default-locale → fallback → key, with namespace strip. */
class TranslationServiceTest {

    private TranslationService svc;

    @BeforeEach
    void setUp() {
        svc = new TranslationService(new ObjectMapper());
        ReflectionTestUtils.setField(svc, "defaultLocale", "en");
        svc.load();
    }

    @Test
    void bundlesLoadedFromClasspath() {
        assertThat(svc.bundles().keySet()).contains("en", "hi");
    }

    @Test
    void resolvesRequestedLocale() {
        assertThat(svc.translate("hashtagcms::links.login", "hi", null)).isEqualTo("लॉगिन");
        assertThat(svc.translate("links.login", "en", null)).isEqualTo("Login");
    }

    @Test
    void stripsNamespacePrefix() {
        assertThat(svc.translate("hashtagcms::links.dashboard", "en", null)).isEqualTo("Admin");
    }

    @Test
    void fallsBackToDefaultLocaleWhenMissing() {
        // French bundle absent -> falls back to English value (not the provided fallback).
        assertThat(svc.translate("hashtagcms::links.login", "fr", "X")).isEqualTo("Login");
    }

    @Test
    void unknownKeyReturnsFallbackThenKey() {
        assertThat(svc.translate("links.does-not-exist", "en", "Fallback")).isEqualTo("Fallback");
        assertThat(svc.translate("links.does-not-exist", "en", null)).isEqualTo("links.does-not-exist");
    }
}
