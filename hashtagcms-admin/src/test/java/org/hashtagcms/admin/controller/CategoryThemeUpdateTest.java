package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.service.ViewRenderer;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** updateThemeAndEtc: only known category_site columns, and always the admin's active site. */
class CategoryThemeUpdateTest {

    /** Records the one update the controller runs. */
    static class RecordingJdbc extends JdbcTemplate {
        String sql;
        Object[] params;
        int calls;

        @Override
        public int update(String sql, Object... args) {
            this.sql = sql;
            this.params = args;
            calls++;
            return 1;
        }
    }

    private final RecordingJdbc jdbc = new RecordingJdbc();
    private final ViewRenderer views = mock(ViewRenderer.class);
    private final CategoryController controller = new CategoryController(mock(org.hashtagcms.admin.cmsmodel.CategoryWrapper.class));

    CategoryThemeUpdateTest() {
        ReflectionTestUtils.setField(controller, "jdbcTemplate", jdbc);
        ReflectionTestUtils.setField(controller, "viewRenderer", views);
        when(views.getActiveAdminSiteId()).thenReturn(4L);
    }

    @Test
    void unknownColumnNamesNeverReachTheSql() {
        controller.updateThemeAndEtc(Map.of(
                "data", Map.of("theme_id", 2, "site_id = 9, x", "evil"),
                "where", Map.of("category_id", 5, "site_id", 9)));
        assertThat(jdbc.sql).contains("theme_id = ?").doesNotContain("evil").doesNotContain("x =");
        assertThat(jdbc.params).containsExactly(2, 5, 4L);
    }

    @Test
    void nothingKnownToChangeMeansNoUpdate() {
        var r = controller.updateThemeAndEtc(Map.of("data", Map.of("drop table", 1), "where", Map.of("category_id", 5)));
        assertThat(r.getBody()).isEqualTo(Map.of("isSaved", false));
        assertThat(jdbc.calls).isZero();
    }
}
