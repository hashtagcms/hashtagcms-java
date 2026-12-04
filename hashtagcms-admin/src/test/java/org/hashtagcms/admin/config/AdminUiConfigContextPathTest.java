package org.hashtagcms.admin.config;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The admin base path must stay a plain path whatever the servlet context path is. */
class AdminUiConfigContextPathTest {

    private AdminUiConfig config(String contextPath, String adminPrefix) {
        AdminUiConfig c = new AdminUiConfig(new AdminProperties());
        c.setContextPath(contextPath);
        ReflectionTestUtils.setField(c, "adminPrefix", adminPrefix);
        return c;
    }

    @Test
    void rootContextGivesPlainAdminPath() {
        assertEquals("/admin", config("/", "/admin").getFullAdminConfig().get("base_path"));
        assertEquals("", config("/", "/admin").getContextPath());
    }

    @Test
    void namedContextAndCustomPrefixAreJoinedOnce() {
        assertEquals("/hashtag-cms/cms-admin",
                config("/hashtag-cms/", "/cms-admin").getFullAdminConfig().get("base_path"));
    }
}
