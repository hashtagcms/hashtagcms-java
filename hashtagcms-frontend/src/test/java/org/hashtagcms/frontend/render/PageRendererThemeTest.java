package org.hashtagcms.frontend.render;

import org.hashtagcms.api.dto.ContentResponse;
import org.hashtagcms.api.dto.MetaData;
import org.hashtagcms.api.dto.ThemeData;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that the frontend renders each category from its associated theme's
 * {@code directory}, and only falls back to the configured {@code htcms.fe.theme}
 * defaults when a theme has no directory.
 */
class PageRendererThemeTest {

    private PageRenderer newRenderer() {
        PageRenderer r = new PageRenderer(null, null);
        // Emulate the @Value-injected configuration defaults.
        ReflectionTestUtils.setField(r, "theme", "modern");
        ReflectionTestUtils.setField(r, "themeAssets", "assets/fe/modern");
        return r;
    }

    private ThemeData themeWithDirectory(String directory) {
        ThemeData t = new ThemeData();
        t.setDirectory(directory);
        return t;
    }

    @Test
    void viewFolderComesFromTheCategoryThemeDirectory() {
        PageRenderer r = newRenderer();
        assertEquals("classic", r.resolveThemeDir(themeWithDirectory("classic")));
        assertEquals("modern", r.resolveThemeDir(themeWithDirectory("modern")));
    }

    @Test
    void assetBaseComesFromTheCategoryThemeDirectory() {
        PageRenderer r = newRenderer();
        assertEquals("assets/fe/classic", r.resolveThemeAssets(themeWithDirectory("classic")));
        assertEquals("assets/fe/modern", r.resolveThemeAssets(themeWithDirectory("modern")));
    }

    @Test
    void skeletonAssetPlaceholdersResolveToTheCategoryThemeDirectory() {
        FrontendHelper helper = new FrontendHelper();
        ReflectionTestUtils.setField(helper, "contextPath", "");
        ReflectionTestUtils.setField(helper, "themeAssets", "assets/fe/modern");

        PageRenderer r = new PageRenderer(null, helper);
        ReflectionTestUtils.setField(r, "theme", "modern");
        ReflectionTestUtils.setField(r, "themeAssets", "assets/fe/modern");
        ReflectionTestUtils.setField(r, "contextPath", "");

        ThemeData theme = themeWithDirectory("classic");
        theme.setSkeleton("<div>%{css_path}%|%{js_path}%|%{img_path}%</div>");
        ContentResponse response = ContentResponse.builder()
                .metaData(MetaData.builder().theme(theme).build())
                .build();

        String html = r.render(response);
        assertTrue(html.contains("assets/fe/classic/css"), "css_path should use the category theme dir");
        assertTrue(html.contains("assets/fe/classic/js"), "js_path should use the category theme dir");
        assertTrue(html.contains("assets/fe/classic/img"), "img_path should use the category theme dir");
        assertTrue(!html.contains("assets/fe/modern"), "no path should fall back to the global theme");
    }

    @Test
    void fallsBackToConfiguredDefaultsWhenDirectoryMissing() {
        PageRenderer r = newRenderer();
        assertEquals("modern", r.resolveThemeDir(themeWithDirectory(null)));
        assertEquals("modern", r.resolveThemeDir(themeWithDirectory("  ")));
        assertEquals("modern", r.resolveThemeDir(null));
        assertEquals("assets/fe/modern", r.resolveThemeAssets(themeWithDirectory(null)));
        assertEquals("assets/fe/modern", r.resolveThemeAssets(null));
    }
}
