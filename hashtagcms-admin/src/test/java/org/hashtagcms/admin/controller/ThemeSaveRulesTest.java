package org.hashtagcms.admin.controller;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** Theme save rules ported from PHP ThemeController::store. */
class ThemeSaveRulesTest {

    /** Knows one hook and one module of site 1; remembers the queries. */
    static class AliasJdbc extends JdbcTemplate {
        final List<String> sql = new ArrayList<>();
        final List<List<Object>> args = new ArrayList<>();

        @Override
        @SuppressWarnings("unchecked")
        public <T> List<T> queryForList(String sql, Class<T> elementType, Object... args) {
            this.sql.add(sql);
            this.args.add(Arrays.asList(args));
            return (List<T>) (sql.contains("FROM hooks") ? List.of("HOOK_HEADER") : List.of("MODULE_MENU"));
        }
    }

    private final AliasJdbc jdbc = new AliasJdbc();
    private final ThemeController controller = new ThemeController(mock(org.hashtagcms.admin.cmsmodel.ThemeWrapper.class));

    ThemeSaveRulesTest() {
        ReflectionTestUtils.setField(controller, "jdbcTemplate", jdbc);
    }

    @Test
    void aGoodSkeletonPasses() {
        assertThat(controller.skeletonError("<body>%{cms.hook.HOOK_HEADER}% %{cms.module.MODULE_MENU}% %{css_path}%</body>", 1L)).isNull();
        assertThat(jdbc.sql.get(1)).contains("site_id = ?").contains("deleted_at IS NULL");
        assertThat(jdbc.args.get(1)).containsExactly(1L, "MODULE_MENU");
    }

    @Test
    void tagsWithSpacesAreRefused() {
        assertThat(controller.skeletonError("%{cms.hook. HOOK_HEADER}% %{css_path}%", 1L))
                .isEqualTo("The following tags contain spaces, which are not allowed: %{cms.hook. HOOK_HEADER}%");
        assertThat(jdbc.sql).isEmpty();
    }

    @Test
    void unknownHooksAndModulesAreNamed() {
        assertThat(controller.skeletonError("%{cms.hook.HOOK_HEADER}% %{cms.hook.HOOK_GONE}%", 1L))
                .isEqualTo("The following hooks are not available: HOOK_GONE");
        assertThat(controller.skeletonError("%{cms.module.MODULE_MENU}% %{cms.module.MODULE_X}% %{cms.module.MODULE_X}%", 1L))
                .isEqualTo("The following modules are not available for this site: MODULE_X");
    }

    @Test
    void directoryIsKebabCase() {
        assertThat(BaseController.kebabLower("Modern Dark")).isEqualTo("modern-dark");
        assertThat(BaseController.kebabLower("fe/Modern")).isEqualTo("fe/modern");
    }
}
