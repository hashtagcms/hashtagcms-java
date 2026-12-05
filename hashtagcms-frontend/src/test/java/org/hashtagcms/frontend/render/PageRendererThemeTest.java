package org.hashtagcms.frontend.render;

import org.hashtagcms.api.dto.ContentResponse;
import org.hashtagcms.api.dto.MetaData;
import org.hashtagcms.api.dto.ThemeData;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that the frontend renders each category from its associated theme's
 * {@code directory} (themes table), with no theme or asset folder taken from properties.
 */
class PageRendererThemeTest {

    private PageRenderer newRenderer() {
        return new PageRenderer(null, null);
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
    void aThemeWithoutADirectoryHasNoFolderAndNoPropertyFallback() {
        PageRenderer r = newRenderer();
        assertNull(r.resolveThemeDir(themeWithDirectory(null)));
        assertNull(r.resolveThemeDir(themeWithDirectory("  ")));
        assertNull(r.resolveThemeDir(null));
        assertNull(r.resolveThemeAssets(themeWithDirectory(null)));
        assertNull(r.resolveThemeAssets(null));
    }

    @Test
    void aPageWhoseThemeHasNoDirectorySaysSo() {
        PageRenderer r = newRenderer();
        ThemeData theme = themeWithDirectory(null);
        theme.setSkeleton("<div>body</div>");
        String html = r.render(ContentResponse.builder().metaData(MetaData.builder().theme(theme).build()).build());
        assertTrue(html.contains("no directory"), html);
    }
}
