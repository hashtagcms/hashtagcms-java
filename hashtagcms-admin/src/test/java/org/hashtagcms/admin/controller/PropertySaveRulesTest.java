package org.hashtagcms.admin.controller;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** Module and site property save rules ported from PHP. */
class PropertySaveRulesTest {

    @Test
    void camelCaseFollowsPhp() {
        assertThat(BaseController.toCamelCase("my-key_name")).isEqualTo("myKeyName");
        assertThat(BaseController.toCamelCase("My Key")).isEqualTo("myKey");
        assertThat(BaseController.toCamelCase("SiteTitle")).isEqualTo("siteTitle");   // already camel case
        assertThat(BaseController.toCamelCase("TITLE")).isEqualTo("title");
        assertThat(BaseController.toCamelCase("  spaced   out ")).isEqualTo("spacedOut");
    }

    @Test
    void sitePropertyNameIsUniquePerSitePlatformAndGroup() {
        var jdbc = new CategorySaveRulesTest.CountingJdbc();
        var controller = new SitepropController(mock(org.hashtagcms.admin.cmsmodel.SitePropWrapper.class));
        ReflectionTestUtils.setField(controller, "jdbcTemplate", jdbc);
        jdbc.answer = 1;
        assertThat(controller.propTaken(1L, 2L, "title", "", 5L)).isTrue();
        assertThat(jdbc.sql).contains("FROM site_props").contains("COALESCE(group_name, '') = ?").contains("deleted_at IS NULL");
        assertThat(jdbc.args).containsExactly(1L, 2L, "title", "", 5L);
        jdbc.answer = 0;
        assertThat(controller.propTaken(1L, 2L, "title", "meta", null)).isFalse();
        assertThat(jdbc.args).containsExactly(1L, 2L, "title", "meta", 0L);
    }
}
