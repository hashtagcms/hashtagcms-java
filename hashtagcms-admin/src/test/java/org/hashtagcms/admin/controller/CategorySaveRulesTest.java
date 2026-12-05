package org.hashtagcms.admin.controller;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/** Category save rules ported from PHP: link_rewrite unique per site, and activation/expiry dates. */
class CategorySaveRulesTest {

    /** Answers the uniqueness count and remembers the query. */
    static class CountingJdbc extends JdbcTemplate {
        String sql;
        Object[] args;
        int answer;

        @Override
        @SuppressWarnings("unchecked")
        public <T> T queryForObject(String sql, Class<T> requiredType, Object... args) {
            this.sql = sql;
            this.args = args;
            return (T) Integer.valueOf(answer);
        }
    }

    private final CountingJdbc jdbc = new CountingJdbc();
    private final CategoryController controller = new CategoryController(mock(org.hashtagcms.admin.cmsmodel.CategoryWrapper.class));

    CategorySaveRulesTest() {
        ReflectionTestUtils.setField(controller, "jdbcTemplate", jdbc);
    }

    @Test
    void linkRewriteIsCheckedWithinTheSiteIgnoringItselfAndDeletedRows() {
        jdbc.answer = 1;
        assertThat(controller.linkRewriteTaken(3L, "news", 7L)).isTrue();
        assertThat(jdbc.sql).contains("site_id = ?").contains("link_rewrite = ?").contains("deleted_at IS NULL").contains("id <> ?");
        assertThat(jdbc.args).containsExactly(3L, "news", 7L);

        jdbc.answer = 0;
        assertThat(controller.linkRewriteTaken(3L, "news", null)).isFalse();
        assertThat(jdbc.args).containsExactly(3L, "news", 0L);
    }

    @Test
    void datesAcceptDatetimeLocalAndPlainFormats() {
        assertThat(CategoryController.parseDateTime(null)).isNull();
        assertThat(CategoryController.parseDateTime(" ")).isNull();
        assertThat(((java.sql.Timestamp) CategoryController.parseDateTime("2026-12-05T10:30")).toLocalDateTime())
                .isEqualTo(LocalDateTime.of(2026, 12, 5, 10, 30));
        assertThat(((java.sql.Timestamp) CategoryController.parseDateTime("2026-12-05 10:30:15")).toLocalDateTime())
                .isEqualTo(LocalDateTime.of(2026, 12, 5, 10, 30, 15));
        assertThat(((java.sql.Timestamp) CategoryController.parseDateTime("2026-12-05")).toLocalDateTime())
                .isEqualTo(LocalDateTime.of(2026, 12, 5, 0, 0));
        assertThatThrownBy(() -> CategoryController.parseDateTime("tomorrow")).isInstanceOf(IllegalArgumentException.class);
    }
}
