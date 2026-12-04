package org.hashtagcms.api.controller;

import org.hashtagcms.api.dto.ContentResponse;
import org.hashtagcms.api.dto.LoadDataRequest;
import org.hashtagcms.api.helpers.LoadDataHelper;
import org.hashtagcms.api.service.LoadDataService;
import io.lettuce.core.RedisException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.hibernate.QueryTimeoutException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import org.apache.http.Header;


@RestController
@RequestMapping({"/sites", "/public/sites"})
public class LoadDataController {

    @Autowired
    private LoadDataHelper loadDataHelper;

    @Autowired
    private LoadDataService loadDataService;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @Value("${cache.enabled:true}")
    private boolean cacheEnabled;

    /** Shared secret that lets the remote-mode frontend receive login-required content (it gates login itself). */
    @Value("${htcms.api.internal-key:${HTCMS_API_INTERNAL_KEY:}}")
    private String internalKey;

    @Autowired
    private tools.jackson.databind.ObjectMapper objectMapper;

    /**
     *
     * Handles the GET request to load data for a specific site.
     * This endpoint retrieves content and menu data from the CMS for a specific site, platform, lang, category(page e.g. home),
     * and store to be displayed on the web or app page. It delivers a structured payload organized by themes, hooks, and modules,
     * along with essential metadata such as language, category, and platform-specific configurations.
     *
     * @param httpRequest The HTTP request object containing client request details
     * @param loadDataRequest The request parameters for loading data
     * @param clientType Platform + version of app/web
     * @return ResponseEntity containing the content response with data to display on app/web
     * @throws Exception
     */
    @GetMapping({"/load-data", "/v1/load-data"})
    public ResponseEntity<ContentResponse> loadData(final HttpServletRequest httpRequest,
                                                  final @Valid LoadDataRequest loadDataRequest,
                                                  @RequestHeader(value = "client_type", required = false) final String clientType) throws Exception {
        ContentResponse data = null;

        Map<String, Object> queryParameters = loadDataHelper.getQueryParameters(httpRequest);
        List<Header> headers = loadDataHelper.getHeaderInfo(httpRequest, loadDataRequest.getSite());

        try {
            data = cacheEnabled
                    ? loadDataService.loadDataCached(loadDataRequest, headers, queryParameters, false)
                    : loadDataService.loadData(loadDataRequest, headers, queryParameters, true);
        } catch (RedisSystemException | RedisException | QueryTimeoutException | RedisConnectionFailureException ex) {
            data =  loadDataService.loadData(loadDataRequest, headers, queryParameters, true);
        }

        // Login-required pages: anonymous callers get the flags, not the content.
        data = org.hashtagcms.api.service.LoginRequiredGuard.protect(data,
                org.hashtagcms.api.service.LoginRequiredGuard.isTrusted(httpRequest, internalKey), objectMapper);
        return ResponseEntity.ok(data);
    }

    /**
     * PHP-parity: {@code ServiceController::loadDataMobile} — the same content payload as
     * {@link #loadData}, but with the server-rendered {@code html} stripped (mobile
     * clients render natively from the module data). PHP reuses the same data source and
     * just {@code unset($result['html'])}.
     */
    @GetMapping({"/load-data-mobile", "/v1/load-data-mobile"})
    public ResponseEntity<ContentResponse> loadDataMobile(final HttpServletRequest httpRequest,
                                                          final @Valid LoadDataRequest loadDataRequest,
                                                          @RequestHeader(value = "client_type", required = false) final String clientType) throws Exception {
        ResponseEntity<ContentResponse> response = loadData(httpRequest, loadDataRequest, clientType);
        ContentResponse data = response.getBody();
        if (data != null) {
            data.setHtml(null);
        }
        return ResponseEntity.ok(data);
    }

    /**
     * PHP-parity: {@code ServiceController::blogLatests} → {@code Page::getLatestBlog} —
     * latest published blog pages for a site/language within a category (default
     * {@code blog}), each with its language row and category slug. Site is resolved by
     * {@code context}, language by iso code (falling back to the site default).
     */
    @GetMapping({"/blog/latests", "/v1/blog/latests", "/blog-latests"})
    public ResponseEntity<?> blogLatests(
            @RequestParam(value = "site", required = false) String site,
            @RequestHeader(value = "x-site", required = false) String siteHeader,
            @RequestParam(value = "lang", required = false) String lang,
            @RequestParam(value = "category", required = false) String category,
            @RequestParam(value = "limit", required = false, defaultValue = "10") int limit) {
        String context = (site != null && !site.isBlank()) ? site : siteHeader;
        if (context == null || context.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("status", 400, "message", "Site context is missing"));
        }
        java.util.List<Map<String, Object>> siteRows = jdbcTemplate.queryForList(
                "SELECT id, lang_id FROM sites WHERE context = ? LIMIT 1", context);
        if (siteRows.isEmpty()) {
            return ResponseEntity.status(404).body(Map.of("status", 404, "message", "Site not found"));
        }
        Long siteId = ((Number) siteRows.get(0).get("id")).longValue();
        Long langId = ((Number) siteRows.get(0).get("lang_id")).longValue();
        if (lang != null && !lang.isBlank()) {
            java.util.List<Long> langRows = jdbcTemplate.query(
                    "SELECT id FROM langs WHERE iso_code = ? LIMIT 1", (rs, n) -> rs.getLong(1), lang);
            if (!langRows.isEmpty()) langId = langRows.get(0);
        }
        String categoryName = (category != null && !category.isBlank()) ? category : "blog";
        int safeLimit = Math.max(1, Math.min(limit, 100));

        java.util.List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT p.id, p.site_id, p.category_id, p.link_rewrite, p.content_type, p.read_count, " +
                "p.position, p.created_at, p.updated_at, c.link_rewrite AS category_link_rewrite, " +
                "pl.name, pl.title, pl.description " +
                "FROM pages p " +
                "JOIN page_langs pl ON pl.page_id = p.id AND pl.lang_id = ? " +
                "JOIN categories c ON c.id = p.category_id " +
                "WHERE p.site_id = ? AND p.content_type = 'blog' AND p.publish_status = 1 " +
                "AND p.deleted_at IS NULL AND c.link_rewrite = ? " +
                "AND (p.publish_at IS NULL OR p.publish_at <= NOW()) " +
                "ORDER BY p.created_at DESC, p.id DESC LIMIT " + safeLimit,
                langId, siteId, categoryName);
        return ResponseEntity.ok(rows);
    }
}
