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
}
