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
@org.hashtagcms.api.config.ConditionalOnApiRoutes
@RequestMapping("/public/sites/v1")
public class LoadDataController {

    @Autowired
    private LoadDataHelper loadDataHelper;

    @Autowired
    private LoadDataService loadDataService;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @Value("${htcms.cache.enabled:true}")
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
    @GetMapping("/load-data")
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
    @GetMapping("/load-data-mobile")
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

    @Autowired
    private org.hashtagcms.api.service.SitemapService sitemapService;

    @Autowired
    private org.hashtagcms.core.repo.jparepos.SiteRepository siteRepository;

    /**
     * PHP {@code ServiceController::sitemap}: what the site's /sitemap.xml lists, as data (see
     * {@link org.hashtagcms.api.service.SitemapService}). A frontend in {@code api} mode builds its sitemap from it.
     */
    @GetMapping("/sitemap")
    public ResponseEntity<?> sitemap(@RequestParam(value = "site", required = false) String site,
                                     @RequestHeader(value = "x-site", required = false) String siteHeader) {
        String context = firstNonBlank(site, siteHeader);
        if (context == null || context.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("message", "Site context is missing.", "status", 400));
        }
        org.hashtagcms.core.model.Site found = siteRepository.findByContext(context.trim());
        if (found == null) {
            return ResponseEntity.status(404).body(Map.of("message", "Site not found.", "status", 404));
        }
        return ResponseEntity.ok(sitemapService.load(found, !cacheEnabled));
    }

    @Autowired
    private org.hashtagcms.api.service.BlogLatestService blogLatestService;

    /**
     * PHP-parity: {@code ServiceController::blogLatests} — latest published blog pages of a site in one language
     * (PHP {@code PageResource} rows), cached per site, lang, platform, category, limit and page. See
     * {@link org.hashtagcms.api.service.BlogLatestService}.
     */
    @GetMapping("/blog/latests")
    public ResponseEntity<?> blogLatests(
            @RequestParam(value = "site", required = false) String site,
            @RequestHeader(value = "x-site", required = false) String siteHeader,
            @RequestParam(value = "lang", required = false) String lang,
            @RequestHeader(value = "x-lang", required = false) String langHeader,
            @RequestParam(value = "platform", required = false) String platform,
            @RequestHeader(value = "x-platform", required = false) String platformHeader,
            @RequestParam(value = "category", required = false) List<String> category,
            @RequestParam(value = "category[]", required = false) List<String> categoryArray,
            @RequestParam(value = "limit", required = false, defaultValue = "10") int limit,
            @RequestParam(value = "page", required = false, defaultValue = "1") int page) {
        String context = firstNonBlank(site, siteHeader);
        String l = firstNonBlank(lang, langHeader);
        String pf = firstNonBlank(platform, platformHeader);
        // ?category=a,b and ?category[]=a&category[]=b both mean a list.
        List<String> cats = new java.util.ArrayList<>();
        if (category != null) cats.addAll(category);
        if (categoryArray != null) cats.addAll(categoryArray);
        String cat = String.join(",", cats.stream().filter(c -> c != null && !c.isBlank()).map(String::trim).toList());
        if (cat.isBlank()) cat = null;
        try {
            return ResponseEntity.ok(cacheEnabled
                    ? blogLatestService.latestCached(context, l, pf, cat, limit, page)
                    : blogLatestService.latest(context, l, pf, cat, limit, page));
        } catch (org.hashtagcms.api.service.BlogLatestService.BlogLatestException e) {
            return ResponseEntity.status(e.getStatus()).body(e.body());
        }
    }

    /**
     * One published blog page by category and link rewrite, with its content, as a {@code PageResource} row (the
     * same keys as {@code blog/latests}). The category defaults to {@code blog}. 404 when there is no such page.
     * A frontend in {@code api} mode uses it for its {@code /blog/story/...} JSON.
     */
    @GetMapping("/blog/story")
    public ResponseEntity<?> blogStory(
            @RequestParam(value = "site", required = false) String site,
            @RequestHeader(value = "x-site", required = false) String siteHeader,
            @RequestParam(value = "lang", required = false) String lang,
            @RequestHeader(value = "x-lang", required = false) String langHeader,
            @RequestParam(value = "category", required = false) String category,
            @RequestParam(value = "link_rewrite", required = false) String linkRewrite) {
        try {
            return blogLatestService.story(firstNonBlank(site, siteHeader), firstNonBlank(lang, langHeader), category, linkRewrite)
                    .<ResponseEntity<?>>map(ResponseEntity::ok)
                    .orElseGet(() -> ResponseEntity.status(404).body(Map.of("message", "Blog post not found", "status", 404)));
        } catch (org.hashtagcms.api.service.BlogLatestService.BlogLatestException e) {
            return ResponseEntity.status(e.getStatus()).body(e.body());
        }
    }

    private static String firstNonBlank(String a, String b) {
        return a != null && !a.isBlank() ? a : (b != null && !b.isBlank() ? b : null);
    }
}
