package org.hashtagcms.frontend.render;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Verifies that a per-render {@link FrontendHelper} copy resolves {@code img()}/
 * {@code asset()} against the category theme's asset base, while leaving the
 * shared bean's global default untouched.
 */
class FrontendHelperTest {

    private FrontendHelper globalHelper() {
        FrontendHelper h = new FrontendHelper();
        ReflectionTestUtils.setField(h, "contextPath", "/app");
        ReflectionTestUtils.setField(h, "themeAssets", "assets/fe/modern");
        ReflectionTestUtils.setField(h, "adminPrefix", "/admin");
        return h;
    }

    @Test
    void themedCopyResolvesAssetsFromTheGivenBase() {
        FrontendHelper themed = globalHelper().withThemeAssets("assets/fe/classic");
        assertEquals("/app/assets/fe/classic/img/logo.png", themed.img("logo.png"));
        assertEquals("/app/assets/fe/classic/css/site.css", themed.asset("css/site.css"));
    }

    @Test
    void blankOverrideKeepsTheConfiguredDefault() {
        FrontendHelper base = globalHelper();
        assertEquals("/app/assets/fe/modern/img/logo.png",
                base.withThemeAssets("  ").img("logo.png"));
        assertEquals("/app/assets/fe/modern/img/logo.png",
                base.withThemeAssets(null).img("logo.png"));
    }

    @Test
    void pathWithoutPrefixIsContextRelative() {
        FrontendHelper h = globalHelper();
        assertEquals("/app/", h.path("/"));
        assertEquals("/app/", h.path(null));
        assertEquals("/app/login", h.path("login"));
        assertEquals("/app/login", h.path("/login"));
        assertEquals("/app/support/privacy-policy", h.path("support/privacy-policy"));
    }

    @Test
    void pathWithLangPlatformPrefixIsMaintained() {
        // mirrors PHP htcms_get_path when hasLangOrPlatformInUrl() is true
        FrontendHelper h = globalHelper().withUrlPrefix("en/web");
        assertEquals("/app/en/web/", h.path("/"));
        assertEquals("/app/en/web/", h.path(null));
        assertEquals("/app/en/web/login", h.path("login"));
        assertEquals("/app/en/web/login", h.path("/login"));
        assertEquals("/app/hi/web/register", globalHelper().withUrlPrefix("hi/web").path("register"));
    }

    @Test
    void blankPrefixDisablesMaintaining() {
        FrontendHelper base = globalHelper();
        assertEquals("/app/login", base.withUrlPrefix("  ").path("login"));
        assertEquals("/app/login", base.withUrlPrefix(null).path("login"));
        // stray slashes in the prefix are trimmed
        assertEquals("/app/en/web/login", base.withUrlPrefix("/en/web/").path("login"));
    }

    @Test
    void adminPathIsNeverLangPrefixed() {
        FrontendHelper h = globalHelper().withUrlPrefix("en/web");
        assertEquals("/app/admin/dashboard", h.adminPath("dashboard"));
        assertEquals("/app/admin/dashboard", h.adminPath("/dashboard"));
        assertEquals("/app/admin", h.adminPath());
        assertEquals("/app/admin", h.adminPath(null));
    }

    @Test
    void copyDoesNotMutateTheSharedBean() {
        FrontendHelper base = globalHelper();
        base.withThemeAssets("assets/fe/classic");
        // the shared singleton still points at its configured default
        assertEquals("/app/assets/fe/modern/img/logo.png", base.img("logo.png"));
        // contextPath is carried into the copy
        assertEquals("/app", base.withThemeAssets("assets/fe/classic").getContextPath());
    }

    @Test
    void mediaResourceResolution() {
        FrontendHelper h = globalHelper();
        assertEquals("/app/media/banner.jpg", h.media("banner.jpg"));
        assertEquals("/app/media/banner.jpg", h.media("/banner.jpg"));
        assertEquals("https://cdn.example.com/banner.jpg", h.media("https://cdn.example.com/banner.jpg"));
        assertEquals("", h.media(null));
        assertEquals("", h.media("  "));
    }

    @Test
    void formatDateAndSanitize() {
        FrontendHelper h = globalHelper();
        java.time.LocalDate date = java.time.LocalDate.of(2026, 9, 13);
        assertEquals("2026-09-13", h.formatDate(date));
        assertEquals("13/09/2026", h.formatDate(date, "dd/MM/yyyy"));
        assertEquals("", h.formatDate(null));

        assertEquals("Hello, world! 1 < 2", h.sanitize("Hello, world! 1 < 2"));
        assertEquals("a <> b", h.sanitize("a <script>alert(1)</script> b"));
        assertEquals("a <> b", h.sanitize("a <SCRIPT src=x>&#47;script> b"));
        assertEquals("", h.sanitize(null));
    }

    @Test
    void breadcrumbGeneration() {
        FrontendHelper h = globalHelper();
        org.hashtagcms.api.dto.CategoryData cat = org.hashtagcms.api.dto.CategoryData.builder()
                .name("Blog")
                .linkRewrite("blog")
                .build();
        java.util.List<java.util.Map<String, Object>> bc = h.breadcrumb(cat, "My Post");
        assertEquals(3, bc.size());
        assertEquals("Home", bc.get(0).get("label"));
        assertEquals(false, bc.get(0).get("active"));
        assertEquals("Blog", bc.get(1).get("label"));
        assertEquals(false, bc.get(1).get("active"));
        assertEquals("My Post", bc.get(2).get("label"));
        assertEquals(true, bc.get(2).get("active"));
    }

    @Test
    void rootContextPathNeverProducesProtocolRelativeLinks() {
        FrontendHelper h = new FrontendHelper();
        h.setContextPath("/");
        ReflectionTestUtils.setField(h, "themeAssets", "assets/fe/modern");
        ReflectionTestUtils.setField(h, "adminPrefix", "/admin");
        assertEquals("/", h.path("/"));
        assertEquals("/login", h.path("login"));
        assertEquals("/admin/dashboard", h.adminPath("dashboard"));
        assertEquals("/assets/fe/modern/img/logo.png", h.img("logo.png"));
    }
}

