package org.hashtagcms.api.service;

import org.hashtagcms.support.CacheConstant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Latest blog pages for the {@code sites/v1/blog/latests} API. Port of PHP {@code DataLoader::blogLatests} and
 * {@code Page::getLatestBlog}: published, scheduled-in pages of the site in one language, newest first, within one
 * category, a comma list of categories, or (when no category is asked for) {@code blog} plus
 * {@code htcms.frontend.more-categories-on-blog-listing}. Each row has PHP's {@code PageResource} fields.
 *
 * <p>The cached variant is keyed with the site prefix in {@link CacheConstant#LOAD_DATA_CACHE}, so clearing a site's
 * load-data cache also clears its blog lists.</p>
 */
@Service
public class BlogLatestService {

    /** Most rows one call returns. PHP has no cap; this keeps a stray {@code limit} from loading a whole table. */
    public static final int MAX_LIMIT = 100;

    private static final DateTimeFormatter DB_DATETIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final JdbcTemplate jdbcTemplate;

    @Value("${htcms.frontend.more-categories-on-blog-listing:}")
    private String moreCategories = "";

    public BlogLatestService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    void setMoreCategories(String moreCategories) {
        this.moreCategories = moreCategories;
    }

    /** A missing or unknown site; the body is PHP's {@code getErrorMessage}: {@code {message, status}}. */
    public static class BlogLatestException extends RuntimeException {
        private final int status;

        public BlogLatestException(int status, String message) {
            super(message);
            this.status = status;
        }

        public int getStatus() {
            return status;
        }

        public Map<String, Object> body() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("message", getMessage());
            m.put("status", status);
            return m;
        }
    }

    /** {@link #latest} through the cache. Errors are thrown, so they are never cached (PHP forgets them). */
    @Cacheable(cacheNames = CacheConstant.LOAD_DATA_CACHE,
            key = "'site=' + #context + '|blog_latests_' + #lang + '_' + #platform + '_' + #category + '_' + #limit + '_' + #page")
    public List<Map<String, Object>> latestCached(String context, String lang, String platform, String category, int limit, int page) {
        return latest(context, lang, platform, category, limit, page);
    }

    /**
     * @param platform only part of the cache key, as in PHP (pages are not filtered by platform)
     * @param page     1-based page, as Laravel's {@code paginate()} reads {@code ?page=}
     */
    public List<Map<String, Object>> latest(String context, String lang, String platform, String category, int limit, int page) {
        long[] siteLang = siteAndLang(context, lang);
        List<String> categories = categories(category);
        int size = Math.max(1, Math.min(limit, MAX_LIMIT));
        int offset = (Math.max(1, page) - 1) * size;

        List<Object> args = new ArrayList<>(List.of(siteLang[0], siteLang[1]));
        args.addAll(categories);
        String sql = SELECT
                + "AND c.link_rewrite IN (" + String.join(",", java.util.Collections.nCopies(categories.size(), "?")) + ") "
                + "ORDER BY p.created_at DESC, p.id DESC LIMIT " + size + " OFFSET " + offset;

        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map<String, Object> r : jdbcTemplate.queryForList(sql, args.toArray())) {
            rows.add(pageResource(r));
        }
        return rows;
    }

    /**
     * One published page of a category by its link rewrite, under the same rules as {@link #latest}, or empty.
     *
     * @param category the category's link rewrite; {@code blog} when blank
     */
    public java.util.Optional<Map<String, Object>> story(String context, String lang, String category, String linkRewrite) {
        if (linkRewrite == null || linkRewrite.isBlank()) return java.util.Optional.empty();
        long[] siteLang = siteAndLang(context, lang);
        String cat = category != null && !category.isBlank() ? category.trim() : "blog";
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                SELECT + "AND c.link_rewrite = ? AND p.link_rewrite = ? ORDER BY p.id DESC LIMIT 1",
                siteLang[0], siteLang[1], cat, linkRewrite.trim());
        return rows.isEmpty() ? java.util.Optional.empty() : java.util.Optional.of(pageResource(rows.get(0)));
    }

    /** Published, scheduled-in pages of one site and language; the caller adds the category filter and the order. */
    private static final String SELECT = "SELECT c.link_rewrite AS category_link_rewrite, u.name AS user_name, p.read_count, "
            + "p.id, p.site_id, p.microsite_id, p.platform_id, p.category_id, p.alias, p.exclude_in_listing, "
            + "p.content_type, p.position, p.link_rewrite, p.menu_placement, p.enable_comments, p.attachment, "
            + "p.img, p.author, p.created_at, p.updated_at, pl.name, pl.title, pl.description, pl.page_content, "
            + "pl.link_relation, pl.target, pl.active_key, "
            // PHP withCount('comments'): Comment uses SoftDeletes, so deleted comments are not counted.
            + "(SELECT COUNT(*) FROM comments cm WHERE cm.category_id = p.category_id AND cm.page_id = p.id "
            + "AND cm.deleted_at IS NULL) AS comments_count "
            + "FROM pages p "
            + "JOIN page_langs pl ON pl.page_id = p.id "
            + "JOIN categories c ON c.id = p.category_id AND c.deleted_at IS NULL "
            + "LEFT JOIN users u ON u.id = p.insert_by "
            + "WHERE p.site_id = ? AND pl.lang_id = ? AND p.publish_status = 1 AND p.deleted_at IS NULL "
            + "AND (p.publish_at IS NULL OR p.publish_at <= CURRENT_TIMESTAMP) "
            + "AND (p.expire_at IS NULL OR p.expire_at >= CURRENT_TIMESTAMP) ";

    /** The site's id and the language's id ({@code lang} by ISO code, else the site's default language). */
    private long[] siteAndLang(String context, String lang) {
        if (context == null || context.isBlank()) {
            throw new BlogLatestException(400, "Site context is missing");
        }
        List<Map<String, Object>> siteRows = jdbcTemplate.queryForList(
                "SELECT id, lang_id FROM sites WHERE context = ? AND deleted_at IS NULL LIMIT 1", context);
        if (siteRows.isEmpty()) {
            throw new BlogLatestException(404, "Site not found");
        }
        long siteId = ((Number) siteRows.get(0).get("id")).longValue();
        long langId = ((Number) siteRows.get(0).get("lang_id")).longValue();
        if (lang != null && !lang.isBlank()) {
            List<Long> langRows = jdbcTemplate.query(
                    "SELECT id FROM langs WHERE iso_code = ? AND deleted_at IS NULL LIMIT 1", (rs, n) -> rs.getLong(1), lang);
            if (!langRows.isEmpty()) langId = langRows.get(0);
        }
        return new long[]{siteId, langId};
    }

    /**
     * PHP: an explicit category (a comma list allowed); without one, {@code blog} plus the configured extra
     * categories.
     */
    List<String> categories(String category) {
        List<String> out = new ArrayList<>();
        if (category != null && !category.isBlank()) {
            for (String c : category.split(",")) {
                if (!c.isBlank()) out.add(c.trim());
            }
        } else {
            out.add("blog");
            if (moreCategories != null) {
                Arrays.stream(moreCategories.split(",")).map(String::trim)
                        .filter(c -> !c.isEmpty() && !out.contains(c)).forEach(out::add);
            }
        }
        return out;
    }

    /** PHP {@code PageResource}: camelCase keys; timestamps as the database text. */
    static Map<String, Object> pageResource(Map<String, Object> r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.get("id"));
        m.put("categoryLinkRewrite", r.get("category_link_rewrite"));
        m.put("userName", r.get("user_name"));
        m.put("readCount", r.get("read_count"));
        m.put("siteId", r.get("site_id"));
        m.put("micrositeId", r.get("microsite_id"));
        m.put("platformId", r.get("platform_id"));
        m.put("categoryId", r.get("category_id"));
        m.put("alias", r.get("alias"));
        m.put("excludeInListing", r.get("exclude_in_listing"));
        m.put("contentType", r.get("content_type"));
        m.put("position", r.get("position"));
        m.put("linkRewrite", r.get("link_rewrite"));
        m.put("menuPlacement", r.get("menu_placement"));
        m.put("enableComments", r.get("enable_comments"));
        m.put("attachment", r.get("attachment"));
        m.put("img", r.get("img"));
        m.put("author", r.get("author"));
        m.put("createdAt", text(r.get("created_at")));
        m.put("updatedAt", text(r.get("updated_at")));
        m.put("name", r.get("name"));
        m.put("title", r.get("title"));
        m.put("description", r.get("description"));
        m.put("pageContent", r.get("page_content"));
        m.put("linkRelation", r.get("link_relation"));
        m.put("target", r.get("target"));
        m.put("activeKey", r.get("active_key"));
        Object count = r.get("comments_count");
        m.put("commentsCount", count instanceof Number n ? n.longValue() : count);
        return m;
    }

    private static Object text(Object v) {
        if (v instanceof Timestamp t) return DB_DATETIME.format(t.toLocalDateTime());
        if (v instanceof java.time.LocalDateTime t) return DB_DATETIME.format(t);
        return v;
    }
}
