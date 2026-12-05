package org.hashtagcms.api.service;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Blog latests follow PHP DataLoader::blogLatests / Page::getLatestBlog. */
class BlogLatestServiceTest {

    /** Answers the site, lang and page queries and remembers the page query. */
    static class FakeJdbc extends JdbcTemplate {
        boolean siteFound = true;
        String pageSql;
        Object[] pageArgs;

        @Override
        public List<Map<String, Object>> queryForList(String sql, Object... args) {
            if (sql.contains("FROM sites")) {
                return siteFound ? List.of(Map.of("id", 3L, "lang_id", 1L)) : List.of();
            }
            pageSql = sql;
            pageArgs = args;
            Map<String, Object> row = new HashMap<>();
            row.put("id", 11L);
            row.put("category_link_rewrite", "blog");
            row.put("user_name", "Ann");
            row.put("link_rewrite", "hello");
            row.put("created_at", Timestamp.valueOf(LocalDateTime.of(2026, 12, 1, 9, 30, 5)));
            row.put("comments_count", 2);
            return List.of(row);
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> List<T> query(String sql, RowMapper<T> rowMapper, Object... args) {
            return (List<T>) List.of(2L);
        }
    }

    private final FakeJdbc jdbc = new FakeJdbc();
    private final BlogLatestService service = new BlogLatestService(jdbc);

    @Test
    void rowsHavePageResourceFields() {
        Map<String, Object> row = service.latest("htcms", "hi", "web", null, 10, 1).get(0);
        assertThat(row).containsEntry("id", 11L).containsEntry("categoryLinkRewrite", "blog")
                .containsEntry("userName", "Ann").containsEntry("linkRewrite", "hello")
                .containsEntry("createdAt", "2026-12-01 09:30:05").containsEntry("commentsCount", 2L)
                .containsKeys("pageContent", "activeKey", "menuPlacement", "excludeInListing");
    }

    @Test
    void filtersLikePhpIncludingExpiry() {
        service.latest("htcms", "hi", null, null, 10, 1);
        assertThat(jdbc.pageSql).contains("p.publish_status = 1").contains("p.deleted_at IS NULL")
                .contains("p.publish_at IS NULL OR p.publish_at <=").contains("p.expire_at IS NULL OR p.expire_at >=")
                .doesNotContain("content_type = 'blog'");
        // site, the lang found by iso code, then the category
        assertThat(jdbc.pageArgs).containsExactly(3L, 2L, "blog");
    }

    @Test
    void categoryListsAndMoreCategories() {
        assertThat(service.categories("news, tech")).containsExactly("news", "tech");
        assertThat(service.categories(null)).containsExactly("blog");
        service.setMoreCategories("news,blog, tech");
        assertThat(service.categories(null)).containsExactly("blog", "news", "tech");
        // an explicit category does not add the extra ones (PHP: only when no category is asked for)
        assertThat(service.categories("story")).containsExactly("story");
    }

    @Test
    void limitIsCappedAndPageBecomesOffset() {
        service.latest("htcms", null, null, null, 500, 3);
        assertThat(jdbc.pageSql).endsWith("LIMIT 100 OFFSET 200");
        service.latest("htcms", null, null, null, 5, 0);
        assertThat(jdbc.pageSql).endsWith("LIMIT 5 OFFSET 0");
    }

    @Test
    void missingOrUnknownSiteIsAnError() {
        assertThatThrownBy(() -> service.latest(" ", null, null, null, 10, 1))
                .isInstanceOfSatisfying(BlogLatestService.BlogLatestException.class, e -> assertThat(e.getStatus()).isEqualTo(400));
        jdbc.siteFound = false;
        assertThatThrownBy(() -> service.latest("nope", null, null, null, 10, 1))
                .isInstanceOfSatisfying(BlogLatestService.BlogLatestException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(404);
                    assertThat(e.body()).containsEntry("message", "Site not found").containsEntry("status", 404);
                });
    }
}
