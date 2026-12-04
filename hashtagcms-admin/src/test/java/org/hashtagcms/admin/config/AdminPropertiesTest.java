package org.hashtagcms.admin.config;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdminPropertiesTest {

    /**
     * Regression: the publish_status toggle icon in listings is rendered by the
     * tabular-view component as {@code <i class="fa <css_value>">}, where css_value
     * is {@code css_0}/{@code css_1}. These MUST carry the FontAwesome glyph or the
     * icon renders blank. Matches PHP config/hashtagcmsadmin.php make_field_as_link.
     */
    @Test
    void publishStatusLinkCarriesFontAwesomeGlyphs() {
        AdminProperties p = new AdminProperties();
        Map<String, String> publish = p.getMakeFieldAsLink().stream()
                .filter(m -> "publish_status".equals(m.get("key")))
                .findFirst().orElse(null);
        assertNotNull(publish, "publish_status make_field_as_link entry must exist");
        assertEquals("publish", publish.get("action"));
        assertEquals("text-warning fa fa-circle-o", publish.get("css_0"));
        assertEquals("text-success fa fa-check-square-o", publish.get("css_1"));
    }

    /** Config parity with PHP hashtagcmsadmin.php (keys that were previously missing). */
    @Test
    void mirrorsRemainingPhpConfigKeys() {
        AdminProperties p = new AdminProperties();
        assertEquals(false, p.isDebugLogging());
        assertEquals(10, p.getChartPages());
        assertEquals(false, p.isJsonQueryInQueryModule());
        assertEquals("media", p.getMedia().getUploadPath());
        assertTrue(p.getImageSupportedByBrowsers().contains("webp"));
        assertTrue(p.getImageSupportedByBrowsers().contains("png"));
    }

    @Test
    void derivesAllThemePathsFromDefaultFolder() {
        AdminProperties p = new AdminProperties();
        assertEquals("be/modern", p.getTheme());
        assertEquals("assets/be/modern", p.getThemeAssets());
        assertEquals("be/modern", p.getResourceDir());
        assertEquals("views/be/modern/common", p.getCommonViewPath());
    }

    @Test
    void switchingThemeFolderRepointsEveryPath() {
        AdminProperties p = new AdminProperties();
        p.setThemeFolder("classic");
        assertEquals("be/classic", p.getTheme());
        assertEquals("assets/be/classic", p.getThemeAssets());
        assertEquals("be/classic", p.getResourceDir());
        assertEquals("views/be/classic/common", p.getCommonViewPath());
    }

    @Test
    void themeBaseIsAlsoConfigurable() {
        AdminProperties p = new AdminProperties();
        p.setThemeBase("backend");
        p.setThemeFolder("v2");
        assertEquals("backend/v2", p.getResourceDir());
        assertEquals("assets/backend/v2", p.getThemeAssets());
    }

    @Test
    void explicitOverrideWinsOverDerivation() {
        AdminProperties p = new AdminProperties();
        p.setThemeFolder("classic");
        p.setResourceDir("custom/dir");
        assertEquals("custom/dir", p.getResourceDir());
        // untouched paths still derive from the folder
        assertEquals("be/classic", p.getTheme());
    }
}
