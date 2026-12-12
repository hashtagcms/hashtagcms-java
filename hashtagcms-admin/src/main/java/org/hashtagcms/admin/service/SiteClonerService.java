package org.hashtagcms.admin.service;

import org.hashtagcms.core.model.Category;
import org.hashtagcms.core.model.Module;
import org.hashtagcms.core.model.Site;
import org.hashtagcms.core.model.Theme;
import org.hashtagcms.core.repo.jparepos.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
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

    @Autowired private SiteRepository siteRepository;
    /** PHP: {@code clearConfigCache($targetSiteId)} once a clone finishes. */
    @Autowired(required = false) private org.hashtagcms.core.cache.SiteConfigCacheEvictor siteConfigCacheEvictor;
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

    /** Number of steps a clone reports (pivots, settings, site defaults, modules by category). */
    public static final int TOTAL_STEPS = 4;

    /** The clone's steps in order (key, label), as the Site Cloner screen shows them. Same in PHP. */
    public static final List<Map.Entry<String, String>> STAGES = List.of(
            Map.entry("attach_pivot_relations", "Languages, platforms and other links"),
            Map.entry("copy_settings", "Modules, themes, categories and properties"),
            Map.entry("update_target_site_defaults", "Site defaults"),
            Map.entry("copy_modules_by_category", "Modules for each category"));

    /**
     * One row per step for the progress bars: {@code done}, {@code running}, {@code failed} or {@code waiting}.
     *
     * @param state      queued, running, completed or failed
     * @param doneSteps  how many steps have finished
     * @param failReason the error, shown on the step that failed
     */
    /** Which result rows (by their component) belong to which step. Same in PHP. */
    public static final Map<String, List<String>> STAGE_COMPONENTS = Map.of(
            "attach_pivot_relations", List.of("platform", "hook", "language", "zone", "country", "currency"),
            "copy_settings", List.of("modules", "staticmodules", "themes", "categories", "siteproperties", "moduleproperties"),
            "update_target_site_defaults", List.of("site_defaults"),
            "copy_modules_by_category", List.of("module_site_copy"));

    public static List<Map<String, Object>> stages(String state, int doneSteps, String failReason) {
        return stages(state, doneSteps, failReason, List.of());
    }

    /**
     * Same, with each step's own result rows ({@code results}: what was copied, skipped or failed) and counts
     * ({@code ok}, {@code failed}).
     */
    public static List<Map<String, Object>> stages(String state, int doneSteps, String failReason, List<?> results) {
        List<Map<String, Object>> rows = new java.util.ArrayList<>();
        for (int i = 0; i < STAGES.size(); i++) {
            String rowState;
            if ("completed".equals(state) || i < doneSteps) rowState = "done";
            else if (i == doneSteps && "running".equals(state)) rowState = "running";
            else if (i == doneSteps && "failed".equals(state)) rowState = "failed";
            else rowState = "waiting";
            Map<String, Object> row = new java.util.LinkedHashMap<>();
            row.put("key", STAGES.get(i).getKey());
            row.put("label", STAGES.get(i).getValue());
            row.put("state", rowState);
            List<String> components = STAGE_COMPONENTS.get(STAGES.get(i).getKey());
            List<Object> mine = new java.util.ArrayList<>();
            int ok = 0;
            for (Object r : results == null ? List.of() : results) {
                if (r instanceof Map<?, ?> m && components.contains(String.valueOf(m.get("component")))) {
                    mine.add(m);
                    if (!Boolean.FALSE.equals(m.get("success"))) ok++;
                }
            }
            row.put("results", mine);
            row.put("ok", ok);
            row.put("failed", mine.size() - ok);
            if ("failed".equals(rowState) && failReason != null) row.put("message", failReason);
            rows.add(row);
        }
        return rows;
    }

    /**
     * {@code htcms.data.parallel} (default true): copy independent tables of a clone at the same
     * time. Never on SQLite, which takes one writer at a time.
     */
    @org.springframework.beans.factory.annotation.Value("${htcms.data.parallel:true}")
    private boolean parallel = true;

    /** {@code htcms.data.parallel-tasks} (default 4): tables copied at once. */
    @org.springframework.beans.factory.annotation.Value("${htcms.data.parallel-tasks:4}")
    private int parallelTasks = 4;

    void setParallel(boolean parallel, int parallelTasks) {
        this.parallel = parallel;
        this.parallelTasks = parallelTasks;
    }

    /** Whether this clone copies tables in parallel: on, and not SQLite. */
    boolean runsInParallel() {
        return parallel && !dialect().isSqlite();
    }

    public List<Map<String, Object>> cloneSite(Long sourceSiteId, Long targetSiteId, Long userId) {
        return cloneSite(sourceSiteId, targetSiteId, userId, 0, new ArrayList<>(), (step, index, message, results) -> { });
    }

    /**
     * Clones from step {@code completedSteps + 1} on, adding to {@code results}, and calls
     * {@code progress} after each step. Used by the background clone job
     * ({@code SiteCloneJobHandler}) to resume where an earlier attempt stopped. Every step
     * only adds what the target is missing, so running one again is harmless.
     */
    public List<Map<String, Object>> cloneSite(Long sourceSiteId, Long targetSiteId, Long userId,
                                               int completedSteps, List<Map<String, Object>> results,
                                               ProgressCallback progress) {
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

        if (completedSteps < 1) {
            attachPivotRelations(targetSiteId, results);
            progress.onStep("attach_pivot_relations", 1, "Attached pivot relations (platforms, hooks, languages, zones, countries, currencies)", results);
        }
        if (completedSteps < 2) {
            copySettings(sourceSiteId, targetSiteId, results);
            progress.onStep("copy_settings", 2, "Copied modules, themes, categories, site/module properties", results);
        }
        if (completedSteps < 3) {
            updateTargetSiteDefaults(sourceSite, targetSite, results);
            progress.onStep("update_target_site_defaults", 3, "Updated target site defaults", results);
        }
        if (completedSteps < 4) {
            copyModulesByCategory(sourceSiteId, targetSiteId, userId != null ? userId : 1L, results);
            progress.onStep("copy_modules_by_category", 4, "Copied modules by category", results);
        }
        if (siteConfigCacheEvictor != null) {
            siteConfigCacheEvictor.clearConfigCache(targetSiteId);
        }
        return results;
    }

    @FunctionalInterface
    public interface ProgressCallback {
        /**
         * @param index   1-based index of the step just completed
         * @param results every result so far
         */
        void onStep(String step, int index, String message, List<Map<String, Object>> results);
    }

    /**
     * Step 1: Attach pivot relations (platforms, hooks, languages, zones, countries, currencies)
     */
    private void attachPivotRelations(Long targetSiteId, List<Map<String, Object>> results) {
        List<String> items = List.of("platform", "hook", "language", "zone", "country", "currency");
        // Six independent pivot tables: copied side by side (one after the other on SQLite).
        List<java.util.concurrent.Callable<Boolean>> tasks = items.stream()
                .map(item -> (java.util.concurrent.Callable<Boolean>) () -> attachAllItems(item, targetSiteId))
                .toList();
        List<org.hashtagcms.support.concurrent.ParallelTasks.Result<Boolean>> outcomes =
                org.hashtagcms.support.concurrent.ParallelTasks.runAll(tasks, runsInParallel(), parallelTasks);
        for (int i = 0; i < items.size(); i++) {
            String item = items.get(i);
            var outcome = outcomes.get(i);
            if (outcome.ok()) {
                boolean success = Boolean.TRUE.equals(outcome.value());
                results.add(Map.of(
                        "component", item,
                        "success", success,
                        "message", success ? capitalize(item) + " copied" : "Unable to copy " + item
                ));
            } else {
                Exception e = outcome.error();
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
                List<Long> ids = jdbcTemplate.queryForList("SELECT id FROM platforms WHERE deleted_at IS NULL", Long.class);
                for (Long id : ids) {
                    jdbcTemplate.update(org.hashtagcms.core.db.SqlDialect.of(jdbcTemplate).insertIgnore("INSERT INTO platform_site (platform_id, site_id) VALUES (?, ?)"), id, targetSiteId);
                }
                yield true;
            }
            case "hook", "hooks" -> {
                List<Long> ids = jdbcTemplate.queryForList("SELECT id FROM hooks WHERE deleted_at IS NULL", Long.class);
                for (Long id : ids) {
                    jdbcTemplate.update(org.hashtagcms.core.db.SqlDialect.of(jdbcTemplate).insertIgnore("INSERT INTO hook_site (hook_id, site_id) VALUES (?, ?)"), id, targetSiteId);
                }
                yield true;
            }
            case "language", "languages", "lang", "langs" -> {
                List<Long> ids = jdbcTemplate.queryForList("SELECT id FROM langs WHERE deleted_at IS NULL", Long.class);
                for (Long id : ids) {
                    jdbcTemplate.update(org.hashtagcms.core.db.SqlDialect.of(jdbcTemplate).insertIgnore("INSERT INTO lang_site (lang_id, site_id, position, created_at, updated_at) VALUES (?, ?, 1, NOW(), NOW())"), id, targetSiteId);
                }
                jdbcTemplate.update("UPDATE sites SET lang_count = (SELECT COUNT(*) FROM lang_site WHERE site_id = ?) WHERE id = ?", targetSiteId, targetSiteId);
                yield true;
            }
            case "zone", "zones" -> {
                List<Long> ids = jdbcTemplate.queryForList("SELECT id FROM zones WHERE deleted_at IS NULL", Long.class);
                for (Long id : ids) {
                    jdbcTemplate.update(org.hashtagcms.core.db.SqlDialect.of(jdbcTemplate).insertIgnore("INSERT INTO site_zone (zone_id, site_id, created_at, updated_at) VALUES (?, ?, NOW(), NOW())"), id, targetSiteId);
                }
                yield true;
            }
            case "country", "countries" -> {
                List<Long> ids = jdbcTemplate.queryForList("SELECT id FROM countries WHERE deleted_at IS NULL", Long.class);
                for (Long id : ids) {
                    jdbcTemplate.update(org.hashtagcms.core.db.SqlDialect.of(jdbcTemplate).insertIgnore("INSERT INTO country_site (country_id, site_id) VALUES (?, ?)"), id, targetSiteId);
                }
                yield true;
            }
            case "currency", "currencies" -> {
                List<Long> ids = jdbcTemplate.queryForList("SELECT id FROM currencies WHERE deleted_at IS NULL", Long.class);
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
        // Categories look up the target's themes and module properties its modules, so those two
        // wait for the first round; the other four have no links between them.
        List<List<String>> rounds = List.of(
                List.of("modules", "staticmodules", "themes", "siteproperties"),
                List.of("categories", "moduleproperties"));
        Map<String, org.hashtagcms.support.concurrent.ParallelTasks.Result<Map<String, Integer>>> outcomes = new HashMap<>();
        for (List<String> round : rounds) {
            List<java.util.concurrent.Callable<Map<String, Integer>>> tasks = round.stream()
                    .map(item -> (java.util.concurrent.Callable<Map<String, Integer>>) () -> copySettingsItem(item, sourceSiteId, targetSiteId))
                    .toList();
            var roundOutcomes = org.hashtagcms.support.concurrent.ParallelTasks.runAll(tasks, runsInParallel(), parallelTasks);
            for (int i = 0; i < round.size(); i++) {
                outcomes.put(round.get(i), roundOutcomes.get(i));
            }
        }
        for (String item : items) {
            var outcome = outcomes.get(item);
            if (outcome.ok()) {
                Map<String, Integer> counts = outcome.value();
                int copied = counts.getOrDefault("copied", 0);
                int ignored = counts.getOrDefault("ignored", 0);
                results.add(Map.of(
                        "component", item,
                        "success", true,
                        "copied", copied,
                        "ignored", ignored,
                        "message", copied + " " + item + " copied and " + ignored + " " + item + " ignored"
                ));
            } else {
                Exception e = outcome.error();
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
                        "SELECT * FROM modules WHERE deleted_at IS NULL AND site_id = ?", sourceSiteId);
                for (Map<String, Object> row : sourceRows) {
                    String alias = (String) row.get("alias");
                    Integer count = jdbcTemplate.queryForObject(
                            "SELECT COUNT(*) FROM modules WHERE deleted_at IS NULL AND site_id = ? AND alias = ?", Integer.class, targetSiteId, alias);
                    if (count != null && count > 0) {
                        ignored++;
                    } else {
                        copyRow("modules", row, Map.of("site_id", targetSiteId, "created_at", now, "updated_at", now));
                        copied++;
                    }
                }
            }
            case "themes" -> {
                List<Map<String, Object>> sourceRows = jdbcTemplate.queryForList(
                        "SELECT * FROM themes WHERE deleted_at IS NULL AND site_id = ?", sourceSiteId);
                for (Map<String, Object> row : sourceRows) {
                    String alias = (String) row.get("alias");
                    Integer count = jdbcTemplate.queryForObject(
                            "SELECT COUNT(*) FROM themes WHERE deleted_at IS NULL AND site_id = ? AND alias = ?", Integer.class, targetSiteId, alias);
                    if (count != null && count > 0) {
                        ignored++;
                    } else {
                        copyRow("themes", row, Map.of("site_id", targetSiteId, "created_at", now, "updated_at", now));
                        copied++;
                    }
                }
            }
            case "siteproperties" -> {
                List<Map<String, Object>> sourceRows = jdbcTemplate.queryForList(
                        "SELECT * FROM site_props WHERE deleted_at IS NULL AND site_id = ?", sourceSiteId);
                for (Map<String, Object> row : sourceRows) {
                    String name = (String) row.get("name");
                    Object platformId = row.get("platform_id");
                    Integer count = jdbcTemplate.queryForObject(
                            "SELECT COUNT(*) FROM site_props WHERE deleted_at IS NULL AND site_id = ? AND name = ? AND " + dialect().nullSafeEquals("platform_id"),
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
                        "SELECT * FROM categories WHERE deleted_at IS NULL AND site_id = ?", sourceSiteId);
                for (Map<String, Object> row : sourceRows) {
                    String linkRewrite = (String) row.get("link_rewrite");
                    Integer count = jdbcTemplate.queryForObject(
                            "SELECT COUNT(*) FROM categories WHERE deleted_at IS NULL AND site_id = ? AND link_rewrite = ?",
                            Integer.class, targetSiteId, linkRewrite);
                    if (count != null && count > 0) {
                        ignored++;
                    } else {
                        Long oldId = ((Number) row.get("id")).longValue();
                        Long newCatId = copyRow("categories", row,
                                Map.of("site_id", targetSiteId, "created_at", now, "updated_at", now));

                        // Copy category_langs
                        List<Map<String, Object>> langRows = jdbcTemplate.queryForList(
                                "SELECT * FROM category_langs WHERE deleted_at IS NULL AND category_id = ?", oldId);
                        for (Map<String, Object> lRow : langRows) {
                            copyRow("category_langs", lRow,
                                    Map.of("category_id", newCatId, "created_at", now, "updated_at", now));
                        }

                        // Copy category_site
                        List<Map<String, Object>> csRows = jdbcTemplate.queryForList(
                                "SELECT * FROM category_site WHERE deleted_at IS NULL AND category_id = ?", oldId);
                        for (Map<String, Object> csRow : csRows) {
                            Long oldThemeId = csRow.get("theme_id") != null ? ((Number) csRow.get("theme_id")).longValue() : null;
                            Long targetThemeId = oldThemeId;
                            if (oldThemeId != null) {
                                List<String> themeAliases = jdbcTemplate.queryForList(
                                        "SELECT alias FROM themes WHERE deleted_at IS NULL AND id = ?", String.class, oldThemeId);
                                String themeAlias = themeAliases.isEmpty() ? null : themeAliases.get(0);
                                if (themeAlias != null) {
                                    List<Long> matched = jdbcTemplate.queryForList(
                                            "SELECT id FROM themes WHERE deleted_at IS NULL AND site_id = ? AND alias = ?", Long.class, targetSiteId, themeAlias);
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
                        "SELECT * FROM static_module_contents WHERE deleted_at IS NULL AND site_id = ?", sourceSiteId);
                for (Map<String, Object> row : sourceRows) {
                    String alias = (String) row.get("alias");
                    Integer count = jdbcTemplate.queryForObject(
                            "SELECT COUNT(*) FROM static_module_contents WHERE deleted_at IS NULL AND site_id = ? AND alias = ?",
                            Integer.class, targetSiteId, alias);
                    if (count != null && count > 0) {
                        ignored++;
                    } else {
                        Long oldId = ((Number) row.get("id")).longValue();
                        Long newId = copyRow("static_module_contents", row,
                                Map.of("site_id", targetSiteId, "created_at", now, "updated_at", now));

                        List<Map<String, Object>> langRows = jdbcTemplate.queryForList(
                                "SELECT * FROM static_module_content_langs WHERE deleted_at IS NULL AND static_module_content_id = ?", oldId);
                        for (Map<String, Object> lRow : langRows) {
                            copyRow("static_module_content_langs", lRow,
                                    Map.of("static_module_content_id", newId, "created_at", now, "updated_at", now));
                        }
                        copied++;
                    }
                }
            }
            case "moduleproperties" -> {
                List<Map<String, Object>> sourceRows = jdbcTemplate.queryForList(
                        "SELECT mp.*, m.alias as module_alias FROM module_props mp JOIN modules m ON mp.module_id = m.id WHERE mp.deleted_at IS NULL AND m.deleted_at IS NULL AND mp.site_id = ?", sourceSiteId);
                for (Map<String, Object> row : sourceRows) {
                    String moduleAlias = (String) row.get("module_alias");
                    List<Long> targetModuleIds = jdbcTemplate.queryForList(
                            "SELECT id FROM modules WHERE deleted_at IS NULL AND site_id = ? AND alias = ?", Long.class, targetSiteId, moduleAlias);
                    if (targetModuleIds.isEmpty()) {
                        ignored++;
                        continue;
                    }
                    Long targetModuleId = targetModuleIds.get(0);
                    String name = (String) row.get("name");
                    Object platformId = row.get("platform_id");

                    Integer count = jdbcTemplate.queryForObject(
                            "SELECT COUNT(*) FROM module_props WHERE deleted_at IS NULL AND site_id = ? AND module_id = ? AND name = ? AND " + dialect().nullSafeEquals("platform_id"),
                            Integer.class, targetSiteId, targetModuleId, name, platformId);
                    if (count != null && count > 0) {
                        ignored++;
                    } else {
                        Long oldId = ((Number) row.get("id")).longValue();
                        Map<String, Object> propRow = new java.util.LinkedHashMap<>(row);
                        propRow.remove("module_alias"); // joined in above, not a module_props column
                        Long newId = copyRow("module_props", propRow,
                                Map.of("site_id", targetSiteId, "module_id", targetModuleId, "created_at", now, "updated_at", now));

                        List<Map<String, Object>> langRows = jdbcTemplate.queryForList(
                                "SELECT * FROM module_prop_langs WHERE deleted_at IS NULL AND module_prop_id = ?", oldId);
                        for (Map<String, Object> lRow : langRows) {
                            copyRow("module_prop_langs", lRow,
                                    Map.of("module_prop_id", newId, "created_at", now, "updated_at", now));
                        }
                        copied++;
                    }
                }
            }
        }

        return Map.of("copied", copied, "ignored", ignored);
    }

    private org.hashtagcms.core.db.SqlDialect dialect() {
        return org.hashtagcms.core.db.SqlDialect.of(jdbcTemplate);
    }

    /**
     * Copies one row read with {@code SELECT * FROM table}: every column except {@code id},
     * with {@code overrides} applied (new site id, new parent id, fresh timestamps). Copying
     * the columns the row actually has keeps the clone in step with the schema instead of a
     * hand-written column list. Returns the new row's id when the table has one.
     */
    Long copyRow(String table, Map<String, Object> source, Map<String, Object> overrides) {
        Map<String, Object> values = new java.util.LinkedHashMap<>(source);
        boolean hasId = values.remove("id") != null || source.containsKey("id");
        values.putAll(overrides);
        List<String> cols = new java.util.ArrayList<>(values.keySet());
        org.hashtagcms.core.db.SqlDialect d = dialect();
        String sql = "INSERT INTO " + table + " ("
                + String.join(", ", cols.stream().map(d::quote).toList()) + ") VALUES ("
                + String.join(", ", java.util.Collections.nCopies(cols.size(), "?")) + ")";
        Object[] args = cols.stream().map(values::get).toArray();
        if (hasId) {
            return org.hashtagcms.core.db.JdbcInserts.insertReturningId(jdbcTemplate, sql, args);
        }
        jdbcTemplate.update(sql, args);
        return null;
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
                        "SELECT link_rewrite FROM categories WHERE deleted_at IS NULL AND id = ?", String.class, sourceSite.getCategoryId());
                if (!srcRewrites.isEmpty()) {
                    List<Long> matched = jdbcTemplate.queryForList(
                            "SELECT id FROM categories WHERE deleted_at IS NULL AND site_id = ? AND link_rewrite = ?", Long.class, targetSite.getId(), srcRewrites.get(0));
                    if (!matched.isEmpty()) {
                        targetCatId = matched.get(0);
                    }
                }
            }

            Long targetThemeId = targetSite.getThemeId();
            if (sourceSite.getThemeId() != null && sourceSite.getThemeId() > 0) {
                List<String> srcAliases = jdbcTemplate.queryForList(
                        "SELECT alias FROM themes WHERE deleted_at IS NULL AND id = ?", String.class, sourceSite.getThemeId());
                if (!srcAliases.isEmpty()) {
                    List<Long> matched = jdbcTemplate.queryForList(
                            "SELECT id FROM themes WHERE deleted_at IS NULL AND site_id = ? AND alias = ?", Long.class, targetSite.getId(), srcAliases.get(0));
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
                    "SELECT id, link_rewrite FROM categories WHERE deleted_at IS NULL AND site_id = ?", sourceSiteId);

            Timestamp now = Timestamp.from(Instant.now());

            for (Map<String, Object> cat : categories) {
                Long sourceCatId = ((Number) cat.get("id")).longValue();
                String linkRewrite = (String) cat.get("link_rewrite");

                List<Long> targetCats = jdbcTemplate.queryForList(
                        "SELECT id FROM categories WHERE deleted_at IS NULL AND site_id = ? AND link_rewrite = ?", Long.class, targetSiteId, linkRewrite);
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
                            "SELECT * FROM module_site WHERE deleted_at IS NULL AND site_id = ? AND platform_id = ? AND category_id = ?",
                            sourceSiteId, platformId, sourceCatId);

                    for (Map<String, Object> ms : moduleSites) {
                        Long sourceModuleId = ((Number) ms.get("module_id")).longValue();
                        List<String> modAliases = jdbcTemplate.queryForList(
                            "SELECT alias FROM modules WHERE deleted_at IS NULL AND id = ?", String.class, sourceModuleId);
                        if (modAliases.isEmpty()) continue;
                        String modAlias = modAliases.get(0);

                        List<Long> targetModIds = jdbcTemplate.queryForList(
                                "SELECT id FROM modules WHERE deleted_at IS NULL AND site_id = ? AND alias = ?", Long.class, targetSiteId, modAlias);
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
