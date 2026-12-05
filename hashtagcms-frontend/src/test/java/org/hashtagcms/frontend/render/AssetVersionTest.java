package org.hashtagcms.frontend.render;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Frontend asset helpers and theme placeholders carry {@code htcms.frontend.version} as {@code ?v=}. */
class AssetVersionTest {

    private FrontendHelper helper(String version) {
        FrontendHelper h = new FrontendHelper();
        ReflectionTestUtils.setField(h, "contextPath", "/app");
        h.setVersion(version);
        return h.withThemeAssets("assets/fe/modern");
    }

    @Test
    void helpersAddTheVersion() {
        FrontendHelper h = helper("42");
        assertEquals("/app/assets/fe/modern/css/app.css?v=42", h.css("app.css"));
        assertEquals("/app/assets/fe/modern/js/app.js?v=42", h.js("/app.js"));
        assertEquals("/app/assets/fe/modern/img/logo.png?v=42", h.image("logo.png"));
        assertEquals("/app/assets/fe/modern/img/logo.png?v=42", h.img("logo.png"));
        assertEquals("/app/assets/fe/modern/fonts/a.woff2?v=42", h.asset("fonts/a.woff2"));
        assertEquals("/app/assets/fe/modern/js/app.js?x=1&v=42", h.asset("js/app.js?x=1"));
    }

    @Test
    void blankVersionAddsNothing() {
        FrontendHelper h = helper("  ");
        assertEquals("/app/assets/fe/modern/css/app.css", h.css("app.css"));
        assertEquals("/app/assets/fe/modern/img/logo.png", h.img("logo.png"));
    }

    @Test
    void placeholdersUseThePhpNames() {
        String in = "%{resource_path}%|%{css_path}%/a.css?v=%{version}%|%{js_path}%|%{image_path}%|%{img_path}%";
        assertEquals("/b|/b/css/a.css?v=7|/b/js|/b/img|/b/img",
                PageRenderer.replaceAssetPlaceholders(in, "/b", "7"));
    }

    @Test
    void blankVersionDropsTheVersionQuery() {
        String in = "<link href=\"%{css_path}%/app.css?v=%{version}%\"><script src=\"%{js_path}%/app.js?x=1&version=%{version}%\">";
        assertEquals("<link href=\"/b/css/app.css\"><script src=\"/b/js/app.js?x=1\">",
                PageRenderer.replaceAssetPlaceholders(in, "/b", ""));
    }
}
