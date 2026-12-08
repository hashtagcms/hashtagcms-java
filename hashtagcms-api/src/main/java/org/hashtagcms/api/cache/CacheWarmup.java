package org.hashtagcms.api.cache;

import lombok.extern.slf4j.Slf4j;
import org.hashtagcms.api.dto.LoadDataRequest;
import org.hashtagcms.api.service.LoadDataService;
import org.hashtagcms.api.service.SiteConfigService;
import org.hashtagcms.core.db.SqlDialect;
import org.hashtagcms.support.concurrent.ParallelTasks;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.Callable;

/**
 * Fills the cache when the application has started, so the first visitors do not pay for it:
 * the site config and the home page's load-data for every site, language and platform the
 * site uses. OFF by default: {@code htcms.cache.warmup.enabled=true}
 * ({@code HTCMS_CACHE_WARMUP_ENABLED}).
 *
 * <p>Runs on a virtual thread after startup, so it never delays the application being ready.
 * Up to {@code htcms.cache.warmup.parallel-tasks} (default 4) pages load at once; on SQLite
 * they load one after the other. Each page is loaded for its own site and language, passed in
 * the request, never taken from whichever thread runs it. Does nothing when the cache is off
 * ({@code htcms.cache.enabled=false}) or the site is not installed yet.</p>
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "htcms.cache.warmup.enabled", havingValue = "true")
public class CacheWarmup {

    private final JdbcTemplate jdbcTemplate;
    private final LoadDataService loadDataService;
    private final SiteConfigService siteConfigService;

    @Value("${htcms.cache.enabled:true}")
    private boolean cacheEnabled = true;

    @Value("${htcms.cache.warmup.parallel-tasks:4}")
    private int parallelTasks = 4;

    @Value("${htcms.frontend.store-id:1}")
    private String storeId = "1";

    public CacheWarmup(JdbcTemplate jdbcTemplate, LoadDataService loadDataService, SiteConfigService siteConfigService) {
        this.jdbcTemplate = jdbcTemplate;
        this.loadDataService = loadDataService;
        this.siteConfigService = siteConfigService;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        if (!cacheEnabled) {
            log.info("[cache-warmup] skipped: htcms.cache.enabled is false");
            return;
        }
        Thread.ofVirtual().name("htcms-cache-warmup").start(this::warm);
    }

    /** One warm-up target: a site's home page in one language on one platform. */
    public record Target(String site, String lang, String platform) {
    }

    /** Loads every target; returns how many loaded. */
    public int warm() {
        long started = System.currentTimeMillis();
        List<Target> targets;
        try {
            targets = targets();
        } catch (RuntimeException e) {
            log.info("[cache-warmup] skipped: {}", e.getMessage());
            return 0;
        }
        if (targets.isEmpty()) {
            log.info("[cache-warmup] nothing to warm (no sites yet)");
            return 0;
        }
        boolean parallel = !SqlDialect.of(jdbcTemplate).isSqlite();
        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (Target t : targets) {
            tasks.add(() -> {
                load(t);
                return true;
            });
        }
        var results = ParallelTasks.runAll(tasks, parallel, parallelTasks);
        int ok = 0;
        for (int i = 0; i < results.size(); i++) {
            if (results.get(i).ok()) {
                ok++;
            } else {
                Target t = targets.get(i);
                log.warn("[cache-warmup] {}/{}/{} not warmed: {}", t.site(), t.lang(), t.platform(),
                        results.get(i).error().getMessage());
            }
        }
        log.info("[cache-warmup] warmed {} of {} home page(s) in {} ms", ok, targets.size(),
                System.currentTimeMillis() - started);
        return ok;
    }

    void load(Target t) throws Exception {
        LoadDataRequest request = LoadDataRequest.builder()
                .site(t.site())
                .lang(t.lang())
                .platform(t.platform())
                .category("/")
                .storeId(storeId)
                .build();
        siteConfigService.getSiteConfigCached(request, false);
        // The same (empty) headers and query parameters as a plain visit, so the cache key matches.
        loadDataService.loadDataCached(request, new ArrayList<>(), new HashMap<>(), false);
    }

    /** Every site with each of its languages and platforms. */
    List<Target> targets() {
        List<Target> out = new ArrayList<>();
        var sites = jdbcTemplate.queryForList("SELECT id, context FROM sites WHERE deleted_at IS NULL ORDER BY id");
        for (var site : sites) {
            long siteId = ((Number) site.get("id")).longValue();
            String context = String.valueOf(site.get("context"));
            List<String> langs = jdbcTemplate.queryForList(
                    "SELECT l.iso_code FROM lang_site ls JOIN langs l ON l.id = ls.lang_id "
                            + "WHERE ls.site_id = ? AND l.deleted_at IS NULL ORDER BY l.id", String.class, siteId);
            List<String> platforms = jdbcTemplate.queryForList(
                    "SELECT p.link_rewrite FROM platform_site ps JOIN platforms p ON p.id = ps.platform_id "
                            + "WHERE ps.site_id = ? AND p.deleted_at IS NULL ORDER BY p.id", String.class, siteId);
            for (String lang : langs) {
                for (String platform : platforms) {
                    out.add(new Target(context, lang.trim(), platform));
                }
            }
        }
        return out;
    }
}
