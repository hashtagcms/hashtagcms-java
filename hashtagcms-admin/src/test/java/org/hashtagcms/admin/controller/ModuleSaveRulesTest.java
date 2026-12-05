package org.hashtagcms.admin.controller;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** Module save rules ported from PHP ModuleController::store. */
class ModuleSaveRulesTest {

    private final CategorySaveRulesTest.CountingJdbc jdbc = new CategorySaveRulesTest.CountingJdbc();
    private final ModuleController controller = new ModuleController(mock(org.hashtagcms.admin.cmsmodel.ModuleWrapper.class));

    ModuleSaveRulesTest() {
        ReflectionTestUtils.setField(controller, "jdbcTemplate", jdbc);
    }

    @Test
    void aliasIsUpperCaseWithUnderscores() {
        assertThat(ModuleController.alias("module header menu")).isEqualTo("MODULE_HEADER_MENU");
        assertThat(ModuleController.alias("MODULE_X")).isEqualTo("MODULE_X");
        assertThat(ModuleController.alias(null)).isNull();
    }

    @Test
    void viewNameIsKebabCaseLikeLaravel() {
        assertThat(ModuleController.viewName("Header Menu")).isEqualTo("header-menu");
        assertThat(ModuleController.viewName("SmokeModule View")).isEqualTo("smokemodule-view");
        assertThat(ModuleController.viewName("components/header")).isEqualTo("components/header");
        assertThat(ModuleController.viewName("  top  story ")).isEqualTo("top-story");
        assertThat(ModuleController.viewName("story 2")).isEqualTo("story2");
        assertThat(ModuleController.viewName("Header")).isEqualTo("header");
    }

    @Test
    void aliasIsUniqueWithinTheSiteIgnoringItselfAndDeletedRows() {
        jdbc.answer = 1;
        assertThat(controller.aliasTaken(2L, "MODULE_X", 9L)).isTrue();
        assertThat(jdbc.sql).contains("FROM modules").contains("site_id = ?").contains("alias = ?")
                .contains("deleted_at IS NULL").contains("id <> ?");
        assertThat(jdbc.args).containsExactly(2L, "MODULE_X", 9L);
        jdbc.answer = 0;
        assertThat(controller.aliasTaken(2L, "MODULE_X", null)).isFalse();
        assertThat(jdbc.args).containsExactly(2L, "MODULE_X", 0L);
    }
}
