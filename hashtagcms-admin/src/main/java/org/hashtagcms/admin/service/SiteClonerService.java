package org.hashtagcms.admin.service;

import org.hashtagcms.core.event.siteclone.SiteCloningCompletedEvent;
import org.hashtagcms.core.event.siteclone.SiteCloningFailedEvent;
import org.hashtagcms.core.event.siteclone.SiteCloningProgressEvent;
import org.hashtagcms.core.event.siteclone.SiteCloningStartedEvent;
import org.hashtagcms.core.model.Category;
import org.hashtagcms.core.model.Module;
import org.hashtagcms.core.model.Site;
import org.hashtagcms.core.model.Theme;
import org.hashtagcms.core.repo.jparepos.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;

/**
 * Clones site configurations, pivot relations, modules, themes, categories, and settings
 * from a source site to a target site. Counterpart of PHP SiteClonerService.
 */
@Service
@Slf4j
public class SiteClonerService {

    private static final int TOTAL_STEPS = 4;

    @Autowired private SiteRepository siteRepository;
    @Autowired private PlatformRepository platformRepository;
    @Autowired private HookRepository hookRepository;
    @Autowired private LangRepository langRepository;
    @Autowired private ZoneRepository zoneRepository;
    @Autowired private CountryRepository countryRepository;
    @Autowired private CurrencyRepository currencyRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private ThemeRepository themeRepository;
    @Autowired private ModuleRepository moduleRepository;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private ApplicationEventPublisher eventPublisher;

    /** PHP {@code CloneSiteJob::$tries}: attempts before a background clone is marked failed. */
    @org.springframework.beans.factory.annotation.Value("${cms.site-cloner.tries:3}")
    private int tries = 3;

    /** PHP {@code CloneSiteJob::$timeout}: seconds a background clone may run, across attempts. */
    @org.springframework.beans.factory.annotation.Value("${cms.site-cloner.timeout-seconds:3600}")
    private long timeoutSeconds = 3600;

    /** Pause before retry n is {@code n * retryDelayMillis}. */
    @org.springframework.beans.factory.annotation.Value("${cms.site-cloner.retry-delay-millis:5000}")
    private long retryDelayMillis = 5000;

    public List<Map<String, Object>> cloneSite(Long sourceSiteId, Long targetSiteId, Long userId) {
        return doClone(sourceSiteId, targetSiteId, userId, (step, index, message) -> { });
    }

    /**
     * Background counterpart of {@link #cloneSite}, run on the {@code siteClonerExecutor}
     * (see {@code AdminAutoConfiguration}) and reported via the {@code SiteCloning*}
     * events — the Java equivalent of PHP's queued {@code CloneSiteJob} plus its
     * {@code SiteCloningStarted/Progress/Completed/Failed} events. Fire-and-forget: the
     * caller gets the job's progress from {@link SiteCloneJobRegistry}, polled by
     * {@code jobId}, not from this method's (non-existent, for a {@code void} {@code
     * @Async} method) return value.
     */
    @Async("siteClonerExecutor")
    public void cloneSiteAsync(Long sourceSiteId, Long targetSiteId, Long userId, String jobId) {
        eventPublisher.publishEvent(new SiteCloningStartedEvent(jobId, sourceSiteId, targetSiteId, userId));
        int maxTries = Math.max(1, tries);
        long deadline = System.currentTimeMillis() + Math.max(1, timeoutSeconds) * 1000L;
        Exception last = null;
        for (int attempt = 1; attempt <= maxTries; attempt++) {
            try {
                List<Map<String, Object>> results = doClone(sourceSiteId, targetSiteId, userId,
                        (step, index, message) -> {
                            if (System.currentTimeMillis() > deadline) {
                                throw new CloneTimeoutException("Site clone exceeded " + timeoutSeconds + "s");
                            }
                            eventPublisher.publishEvent(
                                    new SiteCloningProgressEvent(jobId, step, index, TOTAL_STEPS, message));
                        });
                eventPublisher.publishEvent(new SiteCloningCompletedEvent(jobId, sourceSiteId, targetSiteId, results));
                return;
            } catch (IllegalArgumentException | CloneTimeoutException e) {
                // Bad input or out of time: retrying cannot help.
                last = e;
                break;
            } catch (Exception e) {
                last = e;
                log.warn("Async site clone attempt {}/{} failed (job {}): {}", attempt, maxTries, jobId, e.getMessage());
                if (attempt < maxTries && !sleepBeforeRetry(attempt, deadline)) break;
            }
        }
        log.error("Async site clone failed (job {}): {}", jobId, last != null ? last.getMessage() : "unknown", last);
        eventPublisher.publishEvent(new SiteCloningFailedEvent(jobId, sourceSiteId, targetSiteId,
                last != null ? last.getMessage() : "Site clone failed"));
    }

    /** Waits before the next attempt; false when that would pass the deadline or the thread is interrupted. */
    private boolean sleepBeforeRetry(int attempt, long deadline) {
        long delay = Math.max(0, retryDelayMillis) * attempt;
        if (System.currentTimeMillis() + delay > deadline) return false;
        try {
            Thread.sleep(delay);
            return true;
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /** Raised from the progress callback when a background clone passes its timeout. */
    static final class CloneTimeoutException extends RuntimeException {
        CloneTimeoutException(String message) { super(message); }
    }

    @FunctionalInterface
    private interface ProgressCallback {
        /** @param index 1-based index of the step just completed */
        void onStep(String step, int index, String message);
    }

    private List<Map<String, Object>> doClone(Long sourceSiteId, Long targetSiteId, Long userId, ProgressCallback progress) {
        if (sourceSiteId == null || targetSiteId == null) {
            throw new IllegalArgumentException("Source and target site IDs must be provided");
        }
        if (sourceSiteId.equals(targetSiteId)) {
            throw new IllegalArgumentException("Source and target site cannot be the same");
        }

        Site sourceSite = siteRepository.findById(sourceSiteId)
                .orElseThrow(() -> new IllegalArgumentException("Source site not found: " + sourceSiteId));
        Site targetSite = siteRepository.findById(targetSiteId)
                .orElseThrow(() -> new IllegalArgumentException("Target site not found: " + targetSiteId));

        List<Map<String, Object>> results = new ArrayList<>();

        // Step 1: Attach pivot relations
        attachPivotRelations(targetSiteId, results);
        progress.onStep("attach_pivot_relations", 1, "Attached pivot relations (platforms, hooks, languages, zones, countries, currencies)");

        // Step 2: Copy settings
        copySettings(sourceSiteId, targetSiteId, results);
        progress.onStep("copy_settings", 2, "Copied modules, themes, categories, site/module properties");

        // Step 3: Update target site defaults
        updateTargetSiteDefaults(sourceSite, targetSite, results);
        progress.onStep("update_target_site_defaults", 3, "Updated target site defaults");

        // Step 4: Copy modules by category
        copyModulesByCategory(sourceSiteId, targetSiteId, userId != null ? userId : 1L, results);
        progress.onStep("copy_modules_by_category", 4, "Copied modules by category");

        return results;
    }

    /**
     * Step 1: Attach pivot relations (platforms, hooks, languages, zones, countries, currencies)
     */
    private void attachPivotRelations(Long targetSiteId, List<Map<String, Object>> results) {
        List<String> items = List.of("platform", "hook", "language", "zone", "country", "currency");
        for (String item : items) {
            try {
                boolean success = attachAllItems(item, targetSiteId);
                results.add(Map.of(
                        "component", item,
                        "success", success,
                        "message", success ? capitalize(item) + " copied" : "Unable to copy " + item
                ));
            } catch (Exception e) {
                log.error("Failed to attach {}: {}", item, e.getMessage());
                results.add(Map.of(
                        "component", item,
                        "success", false,
                        "message", "Failed to attach " + item + ": " + e.getMessage()
                ));
            }
        }
    }

    public boolean attachAllItems(String item, Long targetSiteId) {
        return switch (item.toLowerCase()) {
            case "platform", "platforms" -> {
                List<Long> ids = jdbcTemplate.queryForList("SELECT id FROM platforms", Long.class);
                for (Long id : ids) {
                    jdbcTemplate.update(org.hashtagcms.core.db.SqlDialect.of(jdbcTemplate).insertIgnore("INSERT INTO platform_site (platform_id, site_id) VALUES (?, ?)"), id, targetSiteId);
                }
                yield true;
            }
            case "hook", "hooks" -> {
                List<Long> ids = jdbcTemplate.queryForList("SELECT id FROM hooks", Long.class);
                for (Long id : ids) {
                    jdbcTemplate.update(org.hashtagcms.core.db.SqlDialect.of(jdbcTemplate).insertIgnore("INSERT INTO hook_site (hook_id, site_id) VALUES (?, ?)"), id, targetSiteId);
                }
                yield true;
            }
            case "language", "languages", "lang", "langs" -> {
                List<Long> ids = jdbcTemplate.queryForList("SELECT id FROM langs", Long.class);
                for (Long id : ids) {
                    jdbcTemplate.update(org.hashtagcms.core.db.SqlDialect.of(jdbcTemplate).insertIgnore("INSERT INTO lang_site (lang_id, site_id, position, created_at, updated_at) VALUES (?, ?, 1, NOW(), NOW())"), id, targetSiteId);
                }
                jdbcTemplate.update("UPDATE sites SET lang_count = (SELECT COUNT(*) FROM lang_site WHERE site_id = ?) WHERE id = ?", targetSiteId, targetSiteId);
                yield true;
            }
            case "zone", "zones" -> {
                List<Long> ids = jdbcTemplate.queryForList("SELECT id FROM zones", Long.class);
                for (Long id : ids) {
                    jdbcTemplate.update(org.hashtagcms.core.db.SqlDialect.of(jdbcTemplate).insertIgnore("INSERT INTO site_zone (zone_id, site_id, created_at, updated_at) VALUES (?, ?, NOW(), NOW())"), id, targetSiteId);
                }
                yield true;
            }
            case "country", "countries" -> {
                List<Long> ids = jdbcTemplate.queryForList("SELECT id FROM countries", Long.class);
                for (Long id : ids) {
                    jdbcTemplate.update(org.hashtagcms.core.db.SqlDialect.of(jdbcTemplate).insertIgnore("INSERT INTO country_site (country_id, site_id) VALUES (?, ?)"), id, targetSiteId);
                }
                yield true;
            }
            case "currency", "currencies" -> {
                List<Long> ids = jdbcTemplate.queryForList("SELECT id FROM currencies", Long.class);
                for (Long id : ids) {
                    jdbcTemplate.update(org.hashtagcms.core.db.SqlDialect.of(jdbcTemplate).insertIgnore("INSERT INTO currency_site (currency_id, site_id, conversion_rate, markup, markup_type) VALUES (?, ?, 1.0, 0, 'Fixed')"), id, targetSiteId);
                }
                yield true;
            }
            default -> false;
        };
    }

    /**
     * Step 2: Copy settings (modules, staticmodules, themes, categories, siteproperties, moduleproperties)
     */
    private void copySettings(Long sourceSiteId, Long targetSiteId, List<Map<String, Object>> results) {
        List<String> items = List.of("modules", "staticmodules", "themes", "categories", "siteproperties", "moduleproperties");
        for (String item : items) {
            try {
                Map<String, Integer> counts = copySettingsItem(item, sourceSiteId, targetSiteId);
                int copied = counts.getOrDefault("copied", 0);
                int ignored = counts.getOrDefault("ignored", 0);
                results.add(Map.of(
                        "component", item,
                        "success", true,
                        "copied", copied,
                        "ignored", ignored,
                        "message", copied + " " + item + " copied and " + ignored + " " + item + " ignored"
                ));
            } catch (Exception e) {
                log.error("Failed to copy {}: {}", item, e.getMessage());
                results.add(Map.of(
                        "component", item,
                        "success", false,
                        "copied", 0,
                        "ignored", 0,
                        "message", "Failed to copy " + item + ": " + e.getMessage()
                ));
            }
        }
    }

    @Transactional
    public Map<String, Integer> copySettingsItem(String item, Long sourceSiteId, Long targetSiteId) {
        int copied = 0;
        int ignored = 0;
        Timestamp now = Timestamp.from(Instant.now());

        switch (item.toLowerCase()) {
            case "modules" -> {
                List<Map<String, Object>> sourceRows = jdbcTemplate.queryForList(
                        "SELECT * FROM modules WHERE site_id = ?", sourceSiteId);
                for (Map<String, Object> row : sourceRows) {
                    String alias = (String) row.get("alias");
                    Integer count = jdbcTemplate.queryForObject(
                            "SELECT COUNT(*) FROM modules WHERE site_id = ? AND alias = ?", Integer.class, targetSiteId, alias);
                    if (count != null && count > 0) {
                        ignored++;
                    } else {
                        jdbcTemplate.update(
                                "INSERT INTO modules (site_id, name, alias, data_type, query_statement, query_as, data_handler, is_shared, is_seo_module, is_cacheable, cache_group, method_type, service_params, created_at, updated_at) " +
                                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                                targetSiteId, row.get("name"), alias, row.get("data_type"), row.get("query_statement"),
                                row.get("query_as"), row.get("data_handler"), row.get("is_shared"), row.get("is_seo_module"),
                                row.get("is_cacheable"), row.get("cache_group"), row.get("method_type"), row.get("service_params"),
                                now, now
                        );
                        copied++;
                    }
                }
            }
            case "themes" -> {
                List<Map<String, Object>> sourceRows = jdbcTemplate.queryForList(
                        "SELECT * FROM themes WHERE site_id = ?", sourceSiteId);
                for (Map<String, Object> row : sourceRows) {
                    String alias = (String) row.get("alias");
                    Integer count = jdbcTemplate.queryForObject(
                            "SELECT COUNT(*) FROM themes WHERE site_id = ? AND alias = ?", Integer.class, targetSiteId, alias);
                    if (count != null && count > 0) {
                        ignored++;
                    } else {
                        jdbcTemplate.update(
                                "INSERT INTO themes (site_id, name, alias, directory, skeleton, preview_image, created_at, updated_at) " +
                                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                                targetSiteId, row.get("name"), alias, row.get("directory"), row.get("skeleton"),
                                row.get("preview_image"), now, now
                        );
                        copied++;
                    }
                }
            }
            case "siteproperties" -> {
                List<Map<String, Object>> sourceRows = jdbcTemplate.queryForList(
                        "SELECT * FROM site_props WHERE site_id = ?", sourceSiteId);
                for (Map<String, Object> row : sourceRows) {
                    String name = (String) row.get("name");
                    Object platformId = row.get("platform_id");
                    Integer count = jdbcTemplate.queryForObject(
                            "SELECT COUNT(*) FROM site_props WHERE site_id = ? AND name = ? AND platform_id <=> ?",
                            Integer.class, targetSiteId, name, platformId);
                    if (count != null && count > 0) {
                        ignored++;
                    } else {
                        jdbcTemplate.update(
                                "INSERT INTO site_props (site_id, platform_id, name, value, group_name, is_public, created_at, updated_at) " +
                                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                                targetSiteId, platformId, name, row.get("value"), row.get("group_name"),
                                row.get("is_public"), now, now
                        );
                        copied++;
                    }
                }
            }
            case "categories" -> {
                List<Map<String, Object>> sourceRows = jdbcTemplate.queryForList(
                        "SELECT * FROM categories WHERE site_id = ?", sourceSiteId);
                for (Map<String, Object> row : sourceRows) {
                    String linkRewrite = (String) row.get("link_rewrite");
                    Integer count = jdbcTemplate.queryForObject(
                            "SELECT COUNT(*) FROM categories WHERE site_id = ? AND link_rewrite = ?",
                            Integer.class, targetSiteId, linkRewrite);
                    if (count != null && count > 0) {
                        ignored++;
                    } else {
                        Long oldId = ((Number) row.get("id")).longValue();
                        Long newCatId = org.hashtagcms.core.db.JdbcInserts.insertReturningId(jdbcTemplate,
                                "INSERT INTO categories (site_id, parent_id, link_rewrite, is_new, is_login_required, position, publish_status, read_only, created_at, updated_at) " +
                                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                                targetSiteId, row.get("parent_id"), linkRewrite, row.get("is_new"),
                                row.get("is_login_required"), row.get("position"), row.get("publish_status"),
                                row.get("read_only"), now, now
                        );

                        // Copy category_langs
                        List<Map<String, Object>> langRows = jdbcTemplate.queryForList(
                                "SELECT * FROM category_langs WHERE category_id = ?", oldId);
                        for (Map<String, Object> lRow : langRows) {
                            jdbcTemplate.update(
                                    "INSERT INTO category_langs (category_id, lang_id, name, title, excerpt, content, active_key, is_module_assigned, created_at, updated_at) " +
                                            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                                    newCatId, lRow.get("lang_id"), lRow.get("name"), lRow.get("title"),
                                    lRow.get("excerpt"), lRow.get("content"), lRow.get("active_key"),
                                    lRow.get("is_module_assigned"), now, now
                            );
                        }

                        // Copy category_site
                        List<Map<String, Object>> csRows = jdbcTemplate.queryForList(
                                "SELECT * FROM category_site WHERE category_id = ?", oldId);
                        for (Map<String, Object> csRow : csRows) {
                            Long oldThemeId = csRow.get("theme_id") != null ? ((Number) csRow.get("theme_id")).longValue() : null;
                            Long targetThemeId = oldThemeId;
                            if (oldThemeId != null) {
                                String themeAlias = jdbcTemplate.queryForObject(
                                        "SELECT alias FROM themes WHERE id = ?", String.class, oldThemeId);
                                if (themeAlias != null) {
                                    List<Long> matched = jdbcTemplate.queryForList(
                                            "SELECT id FROM themes WHERE site_id = ? AND alias = ?", Long.class, targetSiteId, themeAlias);
                                    if (!matched.isEmpty()) {
                                        targetThemeId = matched.get(0);
                                    }
                                }
                            }
                            jdbcTemplate.update(
                                    "INSERT INTO category_site (category_id, site_id, platform_id, theme_id, icon, icon_css, header_content, footer_content, exclude_in_listing, position, cache_category, created_at, updated_at) " +
                                            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                                    newCatId, targetSiteId, csRow.get("platform_id"), targetThemeId,
                                    csRow.get("icon"), csRow.get("icon_css"), csRow.get("header_content"),
                                    csRow.get("footer_content"), csRow.get("exclude_in_listing"), csRow.get("position"),
                                    csRow.get("cache_category"), now, now
                            );
                        }
                        copied++;
                    }
                }
            }
            case "staticmodules" -> {
                List<Map<String, Object>> sourceRows = jdbcTemplate.queryForList(
                        "SELECT * FROM static_module_contents WHERE site_id = ?", sourceSiteId);
                for (Map<String, Object> row : sourceRows) {
                    String alias = (String) row.get("alias");
                    Integer count = jdbcTemplate.queryForObject(
                            "SELECT COUNT(*) FROM static_module_contents WHERE site_id = ? AND alias = ?",
                            Integer.class, targetSiteId, alias);
                    if (count != null && count > 0) {
                        ignored++;
                    } else {
                        Long oldId = ((Number) row.get("id")).longValue();
                        Long newId = org.hashtagcms.core.db.JdbcInserts.insertReturningId(jdbcTemplate,
                                "INSERT INTO static_module_contents (site_id, title, alias, update_by, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?)",
                                targetSiteId, row.get("title"), alias, row.get("update_by"), now, now
                        );

                        List<Map<String, Object>> langRows = jdbcTemplate.queryForList(
                                "SELECT * FROM static_module_content_langs WHERE static_module_content_id = ?", oldId);
                        for (Map<String, Object> lRow : langRows) {
                            jdbcTemplate.update(
                                    "INSERT INTO static_module_content_langs (static_module_content_id, lang_id, content, created_at, updated_at) VALUES (?, ?, ?, ?, ?)",
                                    newId, lRow.get("lang_id"), lRow.get("content"), now, now
                            );
                        }
                        copied++;
                    }
                }
            }
            case "moduleproperties" -> {
                List<Map<String, Object>> sourceRows = jdbcTemplate.queryForList(
                        "SELECT mp.*, m.alias as module_alias FROM module_props mp JOIN modules m ON mp.module_id = m.id WHERE mp.site_id = ?", sourceSiteId);
                for (Map<String, Object> row : sourceRows) {
                    String moduleAlias = (String) row.get("module_alias");
                    List<Long> targetModuleIds = jdbcTemplate.queryForList(
                            "SELECT id FROM modules WHERE site_id = ? AND alias = ?", Long.class, targetSiteId, moduleAlias);
                    if (targetModuleIds.isEmpty()) {
                        ignored++;
                        continue;
                    }
                    Long targetModuleId = targetModuleIds.get(0);
                    String name = (String) row.get("name");
                    Object platformId = row.get("platform_id");

                    Integer count = jdbcTemplate.queryForObject(
                            "SELECT COUNT(*) FROM module_props WHERE site_id = ? AND module_id = ? AND name = ? AND platform_id <=> ?",
                            Integer.class, targetSiteId, targetModuleId, name, platformId);
                    if (count != null && count > 0) {
                        ignored++;
                    } else {
                        Long oldId = ((Number) row.get("id")).longValue();
                        Long newId = org.hashtagcms.core.db.JdbcInserts.insertReturningId(jdbcTemplate,
                                "INSERT INTO module_props (site_id, module_id, platform_id, name, value, group_name, is_public, created_at, updated_at) " +
                                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                                targetSiteId, targetModuleId, platformId, name, row.get("value"),
                                row.get("group_name"), row.get("is_public"), now, now
                        );

                        List<Map<String, Object>> langRows = jdbcTemplate.queryForList(
                                "SELECT * FROM module_prop_langs WHERE module_prop_id = ?", oldId);
                        for (Map<String, Object> lRow : langRows) {
                            jdbcTemplate.update(
                                    "INSERT INTO module_prop_langs (module_prop_id, lang_id, value, created_at, updated_at) VALUES (?, ?, ?, ?, ?)",
                                    newId, lRow.get("lang_id"), lRow.get("value"), now, now
                            );
                        }
                        copied++;
                    }
                }
            }
        }

        return Map.of("copied", copied, "ignored", ignored);
    }

    /**
     * Step 3: Update target site defaults (category, theme, platform, lang, country)
     */
    private void updateTargetSiteDefaults(Site sourceSite, Site targetSite, List<Map<String, Object>> results) {
        results.add(Map.of("message", "----------------------------------------", "component", "", "success", true));
        try {
            Long targetCatId = targetSite.getCategoryId();
            if (sourceSite.getCategoryId() != null && sourceSite.getCategoryId() > 0) {
                List<String> srcRewrites = jdbcTemplate.queryForList(
                        "SELECT link_rewrite FROM categories WHERE id = ?", String.class, sourceSite.getCategoryId());
                if (!srcRewrites.isEmpty()) {
                    List<Long> matched = jdbcTemplate.queryForList(
                            "SELECT id FROM categories WHERE site_id = ? AND link_rewrite = ?", Long.class, targetSite.getId(), srcRewrites.get(0));
                    if (!matched.isEmpty()) {
                        targetCatId = matched.get(0);
                    }
                }
            }

            Long targetThemeId = targetSite.getThemeId();
            if (sourceSite.getThemeId() != null && sourceSite.getThemeId() > 0) {
                List<String> srcAliases = jdbcTemplate.queryForList(
                        "SELECT alias FROM themes WHERE id = ?", String.class, sourceSite.getThemeId());
                if (!srcAliases.isEmpty()) {
                    List<Long> matched = jdbcTemplate.queryForList(
                            "SELECT id FROM themes WHERE site_id = ? AND alias = ?", Long.class, targetSite.getId(), srcAliases.get(0));
                    if (!matched.isEmpty()) {
                        targetThemeId = matched.get(0);
                    }
                }
            }

            jdbcTemplate.update(
                    "UPDATE sites SET category_id = ?, theme_id = ?, platform_id = ?, lang_id = ?, country_id = ? WHERE id = ?",
                    targetCatId, targetThemeId, sourceSite.getPlatformId(), sourceSite.getLangId(), sourceSite.getCountryId(), targetSite.getId());

            results.add(Map.of(
                    "component", "site_defaults",
                    "success", true,
                    "message", "Target site defaults updated successfully"
            ));
        } catch (Exception e) {
            log.error("Failed to update site defaults: {}", e.getMessage());
            results.add(Map.of(
                    "component", "site_defaults",
                    "success", false,
                    "message", "Failed to update target site defaults: " + e.getMessage()
            ));
        }
    }

    /**
     * Step 4: Copy modules by category across platforms (module_site)
     */
    private void copyModulesByCategory(Long sourceSiteId, Long targetSiteId, Long userId, List<Map<String, Object>> results) {
        try {
            List<Long> platforms = jdbcTemplate.queryForList(
                    "SELECT platform_id FROM platform_site WHERE site_id = ?", Long.class, sourceSiteId);
            List<Map<String, Object>> categories = jdbcTemplate.queryForList(
                    "SELECT id, link_rewrite FROM categories WHERE site_id = ?", sourceSiteId);

            Timestamp now = Timestamp.from(Instant.now());

            for (Map<String, Object> cat : categories) {
                Long sourceCatId = ((Number) cat.get("id")).longValue();
                String linkRewrite = (String) cat.get("link_rewrite");

                List<Long> targetCats = jdbcTemplate.queryForList(
                        "SELECT id FROM categories WHERE site_id = ? AND link_rewrite = ?", Long.class, targetSiteId, linkRewrite);
                if (targetCats.isEmpty()) {
                    results.add(Map.of(
                            "component", "module_site_copy",
                            "success", false,
                            "message", "Could not find category " + linkRewrite + " in target site"
                    ));
                    continue;
                }
                Long targetCatId = targetCats.get(0);

                for (Long platformId : platforms) {
                    List<Map<String, Object>> moduleSites = jdbcTemplate.queryForList(
                            "SELECT * FROM module_site WHERE site_id = ? AND platform_id = ? AND category_id = ?",
                            sourceSiteId, platformId, sourceCatId);

                    for (Map<String, Object> ms : moduleSites) {
                        Long sourceModuleId = ((Number) ms.get("module_id")).longValue();
                        List<String> modAliases = jdbcTemplate.queryForList(
                            "SELECT alias FROM modules WHERE id = ?", String.class, sourceModuleId);
                        if (modAliases.isEmpty()) continue;
                        String modAlias = modAliases.get(0);

                        List<Long> targetModIds = jdbcTemplate.queryForList(
                                "SELECT id FROM modules WHERE site_id = ? AND alias = ?", Long.class, targetSiteId, modAlias);
                        if (targetModIds.isEmpty()) continue;
                        Long targetModId = targetModIds.get(0);

                        jdbcTemplate.update(
                                org.hashtagcms.core.db.SqlDialect.of(jdbcTemplate).upsert(
                                        "INSERT INTO module_site (site_id, microsite_id, platform_id, category_id, hook_id, module_id, position, publish_status, insert_by, update_by, approved_by, created_at, updated_at) " +
                                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                                        java.util.List.of("site_id", "platform_id", "category_id", "hook_id", "module_id"),
                                        java.util.List.of("position", "publish_status", "updated_at")),
                                targetSiteId, ms.get("microsite_id") != null ? ms.get("microsite_id") : 0, platformId, targetCatId,
                                ms.get("hook_id"), targetModId, ms.get("position"), ms.get("publish_status"),
                                userId, userId, userId, now, now
                        );
                    }

                    results.add(Map.of(
                            "component", "module_site_copy",
                            "success", true,
                            "message", "Modules are copied for the category - " + linkRewrite + ", platform: " + platformId
                    ));
                }
            }
        } catch (Exception e) {
            log.error("Failed to copy modules by category: {}", e.getMessage());
            results.add(Map.of(
                    "component", "module_site_copy",
                    "success", false,
                    "message", "Failed to copy modules by category: " + e.getMessage()
            ));
        }
    }

    private String capitalize(String str) {
        if (str == null || str.isEmpty()) return str;
        return Character.toUpperCase(str.charAt(0)) + str.substring(1);
    }
}
