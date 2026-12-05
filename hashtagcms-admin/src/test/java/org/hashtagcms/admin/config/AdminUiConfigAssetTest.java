package org.hashtagcms.admin.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** {@code asset()} is the Java {@code htcms_admin_asset}: theme-folder path plus {@code ?v=<htcms.admin.version>}. */
class AdminUiConfigAssetTest {

    private AdminUiConfig config(String contextPath, String version, String themeFolder) {
        AdminProperties props = new AdminProperties();
        props.setVersion(version);
        props.setThemeFolder(themeFolder);
        AdminUiConfig c = new AdminUiConfig(props);
        c.setContextPath(contextPath);
        return c;
    }

    @Test
    void assetFollowsThemeFolderAndCarriesVersion() {
        AdminUiConfig c = config("/hashtag-cms", "99", "classic");
        assertEquals("/hashtag-cms/assets/be/classic", c.getAssetBase());
        assertEquals("/hashtag-cms/assets/be/classic/css/app.css?v=99", c.asset("css/app.css"));
        assertEquals("/hashtag-cms/assets/be/classic/js/a.js?x=1&v=99", c.asset("/js/a.js?x=1"));
    }

    @Test
    void blankVersionAddsNothing() {
        assertEquals("/assets/be/modern/img/logo.png", config("/", "", "modern").asset("img/logo.png"));
    }
}
