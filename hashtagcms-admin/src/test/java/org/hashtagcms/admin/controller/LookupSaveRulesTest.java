package org.hashtagcms.admin.controller;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** Hook, platform and static module uniqueness rules ported from PHP. */
class LookupSaveRulesTest {

    private final CategorySaveRulesTest.CountingJdbc jdbc = new CategorySaveRulesTest.CountingJdbc();

    private <T> T withJdbc(T controller) {
        ReflectionTestUtils.setField(controller, "jdbcTemplate", jdbc);
        return controller;
    }

    @Test
    void hookAliasIsUniqueAmongLiveHooks() {
        var c = withJdbc(new HookController(mock(org.hashtagcms.admin.cmsmodel.HookWrapper.class)));
        jdbc.answer = 1;
        assertThat(c.aliasTaken("HOOK_X", 3L)).isTrue();
        assertThat(jdbc.sql).contains("FROM hooks").contains("deleted_at IS NULL").contains("id <> ?");
        assertThat(jdbc.args).containsExactly("HOOK_X", 3L);
    }

    @Test
    void platformLinkRewriteIsWordCharactersAndUnique() {
        assertThat(PlatformController.LINK_REWRITE.matcher("web_app2").matches()).isTrue();
        assertThat(PlatformController.LINK_REWRITE.matcher("web-app").matches()).isFalse();
        assertThat(PlatformController.LINK_REWRITE.matcher("").matches()).isFalse();
        var c = withJdbc(new PlatformController(mock(org.hashtagcms.admin.cmsmodel.PlatformWrapper.class)));
        jdbc.answer = 0;
        assertThat(c.linkRewriteTaken("web", null)).isFalse();
        assertThat(jdbc.sql).contains("FROM platforms").contains("link_rewrite = ?");
        assertThat(jdbc.args).containsExactly("web", 0L);
    }

    @Test
    void staticModuleAliasIsUniquePerSite() {
        var c = withJdbc(new StaticmoduleController(mock(org.hashtagcms.admin.cmsmodel.StaticModuleContentWrapper.class)));
        jdbc.answer = 1;
        assertThat(c.aliasTaken(2L, "FOOTER_TEXT", null)).isTrue();
        assertThat(jdbc.sql).contains("FROM static_module_contents").contains("site_id = ?");
        assertThat(jdbc.args).containsExactly(2L, "FOOTER_TEXT", 0L);
    }
}
