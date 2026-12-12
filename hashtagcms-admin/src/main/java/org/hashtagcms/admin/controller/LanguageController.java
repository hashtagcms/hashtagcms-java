package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.cmsmodel.LangWrapper;
import org.hashtagcms.admin.util.HashtagCmsValidator;
import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.admin.service.ViewRenderer;
import org.hashtagcms.core.model.Lang;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Map;

/**
 * Default {@code /language} admin controller.
 * Registered as an overridable default bean in {@code AdminAutoConfiguration}.
 */
@HashtagAdminController
@RequestMapping("/language")
public class LanguageController extends BaseController<Lang, Long> {



    @Autowired private HashtagCmsValidator validator;
    @Autowired private org.hashtagcms.core.repo.jparepos.LangRepository langRepository;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;
    @Autowired private org.hashtagcms.admin.service.LangDataCopier langDataCopier;
    @Autowired private org.springframework.context.ApplicationEventPublisher eventPublisher;
    @Autowired private org.hashtagcms.admin.jobs.BackgroundJobs backgroundJobs;
    @Autowired private org.springframework.transaction.PlatformTransactionManager transactionManager;

    /** Queue acknowledgement returned by PHP {@code Lang::copyLangData(..., isQueue=true)}. */
    private static final java.util.List<Map<String, Object>> QUEUED = java.util.List.of(
            Map.of("table", "Queue", "status", 1, "message", "Process has been added in the queue."));

    public LanguageController(LangWrapper langWrapper) {
        super(langWrapper);
    }



    protected void configure() {
        dataFields("id", "name", "iso_code", "language_code", "created_at", "updated_at");
        minResults(1);
        actionFields("edit", "delete");
        // Translator entry in the listing action bar (PHP: moreActionBarItems).
        moreActionBarItems(java.util.List.of(
                java.util.Map.of(
                        "label", "Translator",
                        "as", "icon",
                        "icon_css", "fa fa-language",
                        "action", "language/translator"
                )
        ));
    }

    /**
     * PHP-parity: {@code LanguageController::translator} — renders the content-copier UI
     * ({@code language/translator}) seeded with the languages and the copyable
     * {@code *_langs} tables, so per-table content can be cloned from one language to
     * another.
     */
    @org.springframework.web.bind.annotation.GetMapping({"/translator", "/translator/{id}"})
    public String translator(@org.springframework.web.bind.annotation.PathVariable(required = false) Long id, Model model) {
        java.util.List<Map<String, Object>> languages = new java.util.ArrayList<>();
        for (Lang l : langRepository.findAll()) {
            Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("id", l.getId());
            m.put("name", l.getName());
            m.put("iso_code", l.getIsoCode());
            languages.add(m);
        }
        Map<String, Object> viewData = new java.util.HashMap<>();
        viewData.put("languages", languages);
        viewData.put("langTables", getAllLangTables());
        viewData.put("backURL", basePath2);
        viewData.put("actionPerformed", "translation");
        viewData.put("id", id != null ? id : 0);
        viewData.put("moduleName", "Language");
        viewData.put("controllerName", "language");
        return viewRenderer.render(viewRenderer.view("language/translator"), viewData, model);
    }

    /**
     * PHP-parity: {@code LanguageController::translateNow} — copies content rows of the
     * selected {@code *_langs} tables from a source language to a target language (only
     * when the target has no rows yet), returning a per-table status report.
     *
     * <p>Like PHP ({@code copyLangData(..., isQueue=true)}) the copy runs in the background:
     * a {@link org.hashtagcms.core.event.lang.CopyLangDataEvent} is published and
     * {@code CopyLangDataListener} queues a durable {@code lang-copy} job for it. The
     * response acknowledges the queued job and returns its {@code job_id}, which
     * {@link #copyStatus} reports on.</p>
     */
    @PostMapping("/translateNow")
    @org.springframework.web.bind.annotation.ResponseBody
    public org.springframework.http.ResponseEntity<?> translateNow(
            @RequestParam(required = false) Map<String, Object> formParams,
            @org.springframework.web.bind.annotation.RequestBody(required = false) Map<String, Object> bodyParams) {
        // The admin's Content Copier posts JSON ({sourceLang, targetLang, tables: [...]});
        // form posts are accepted too.
        Map<String, Object> request = bodyParams != null && !bodyParams.isEmpty() ? bodyParams
                : (formParams != null ? formParams : Map.of());
        var validation = validator.validate(request, Map.of(
                "sourceLang", "required|integer",
                "targetLang", "required|integer",
                "tables", "required"
        ));
        if (validation.fails()) {
            return org.springframework.http.ResponseEntity.badRequest().body(Map.of("errors", validation.getErrors()));
        }

        Long sourceLang = Long.valueOf(String.valueOf(request.get("sourceLang")).trim());
        Long targetLang = Long.valueOf(String.valueOf(request.get("targetLang")).trim());

        // tables may arrive as repeated params (Map keeps first) — read all raw values.
        java.util.List<String> tables = new java.util.ArrayList<>();
        if (request.get("tables") instanceof java.util.Collection<?> list) {
            for (Object v : list) if (v != null && !v.toString().isBlank()) tables.add(v.toString().trim());
        }
        if (tables.isEmpty()) try {
            var attrs = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
            if (attrs instanceof org.springframework.web.context.request.ServletRequestAttributes sa) {
                String[] vals = sa.getRequest().getParameterValues("tables");
                if (vals != null) for (String v : vals) if (v != null && !v.isBlank()) tables.add(v.trim());
            }
        } catch (Exception ignored) {}
        if (tables.isEmpty()) {
            for (String v : String.valueOf(request.get("tables")).split(",")) {
                if (!v.isBlank()) tables.add(v.trim());
            }
        }

        String jobId = org.hashtagcms.admin.jobs.BackgroundJobs.newJobId("langcopy");
        try {
            eventPublisher.publishEvent(new org.hashtagcms.core.event.lang.CopyLangDataEvent(sourceLang, targetLang, tables, jobId));
        } catch (Exception e) {
            return org.springframework.http.ResponseEntity.status(503).body(Map.of("isSaved", 0,
                    "message", java.util.List.of(Map.of("table", "Queue", "status", 0,
                            "message", "Could not queue the copy: " + e.getMessage()))));
        }
        return org.springframework.http.ResponseEntity.ok(Map.of("isSaved", 1, "message", QUEUED, "job_id", jobId));
    }

    /** Status of a language copy queued by {@link #translateNow}: queued, processing, retrying, completed or failed. */
    @org.springframework.web.bind.annotation.GetMapping("/copy/status/{jobId}")
    @org.springframework.web.bind.annotation.ResponseBody
    public org.springframework.http.ResponseEntity<?> copyStatus(@org.springframework.web.bind.annotation.PathVariable("jobId") String jobId) {
        return backgroundJobs.status(jobId, org.hashtagcms.admin.jobs.LangCopyJobHandler.TYPE)
                .<org.springframework.http.ResponseEntity<?>>map(org.springframework.http.ResponseEntity::ok)
                .orElseGet(() -> org.springframework.http.ResponseEntity.status(404)
                        .body(Map.of("status", 404, "message", "Job not found or expired")));
    }

    /**
     * All {@code *_langs} tables that have a base table (PHP: {@code Lang::getAllLangTables}).
     * Returned as {@code {name, baseTable}} maps for the copier's table picker.
     */
    private java.util.List<Map<String, Object>> getAllLangTables() {
        java.util.List<Map<String, Object>> result = new java.util.ArrayList<>();
        try {
            java.util.List<String> tables = jdbcTemplate.query(
                    org.hashtagcms.core.db.SqlDialect.of(jdbcTemplate).listTablesSql(true),
                    (rs, rowNum) -> rs.getString(1), "%\\_langs");
            for (String t : tables) {
                Map<String, Object> m = new java.util.LinkedHashMap<>();
                m.put("name", t);
                m.put("baseTable", t.substring(0, t.length() - "_langs".length()));
                result.add(m);
            }
        } catch (Exception ignored) {}
        return result;
    }

    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request, Model model) {
        var validation = validator.validate(request, Map.of(
                "name", "required|max:100",
                "iso_code", "required|max:10",
                "language_code", "required|max:10"
        ));
        if (validation.fails()) return validationError(validation, request, model);

        Map<String, Object> saveData = pick(request, "id", "name", "iso_code", "language_code", "date_format_lite", "date_format_full", "is_rtl");
        Long userId = (viewRenderer != null && viewRenderer.getUser() != null) ? viewRenderer.getUser().getId() : 1L;
        boolean isCreate = !request.containsKey("id") || "0".equals(String.valueOf(request.get("id"))) || String.valueOf(request.get("id")).isBlank();
        if (isCreate) saveData.put("insert_by", userId);
        saveData.put("update_by", userId);

        String view = saveEntityData(request, saveData, model);
        if (isCreate) {
            afterCreate(String.valueOf(request.get("iso_code")).trim());
        }
        return view;
    }

    /**
     * PHP-parity: after a language is created, queue a copy of every {@code *_langs}
     * table from the site's default language (else the first language) into it, then refresh the active site's
     * {@code lang_count}. Failures are logged and never undo the saved language.
     */
    private void afterCreate(String isoCode) {
        Long siteId = null;
        try {
            siteId = viewRenderer != null ? viewRenderer.getActiveAdminSiteId() : null;
        } catch (Exception ignored) {
            // no active site: copy from the first language
        }
        try {
            java.util.List<Long> newIds = jdbcTemplate.queryForList(
                    "SELECT id FROM langs WHERE iso_code = ? ORDER BY id DESC LIMIT 1", Long.class, isoCode);
            if (!newIds.isEmpty()) {
                Long source = copySourceLangId(siteId, newIds.get(0));
                if (source != null) {
                    eventPublisher.publishEvent(new org.hashtagcms.core.event.lang.CopyLangDataEvent(
                            source, newIds.get(0), langDataCopier.langTables()));
                }
            }
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger(LanguageController.class)
                    .error("Error adding language to queue: {}", e.getMessage());
        }
        try {
            if (siteId != null) {
                jdbcTemplate.update("UPDATE sites SET lang_count = (SELECT COUNT(*) FROM lang_site WHERE site_id = ?) WHERE id = ?",
                        siteId, siteId);
            }
        } catch (Exception ignored) {
            // PHP swallows lang_count refresh failures too.
        }
    }

    /**
     * The language a new language's content is copied from (PHP {@code LanguageController::copySourceLangId}):
     * the site's default language when it exists, otherwise the first language; null when there is no other.
     */
    Long copySourceLangId(Long siteId, Long newLangId) {
        if (siteId != null) {
            java.util.List<Long> siteLang = jdbcTemplate.queryForList(
                    "SELECT l.id FROM sites s JOIN langs l ON l.id = s.lang_id WHERE s.id = ? AND l.id <> ? AND l.deleted_at IS NULL",
                    Long.class, siteId, newLangId);
            if (!siteLang.isEmpty() && siteLang.get(0) != null) return siteLang.get(0);
        }
        java.util.List<Long> first = jdbcTemplate.queryForList(
                "SELECT id FROM langs WHERE id <> ? AND deleted_at IS NULL ORDER BY id ASC LIMIT 1", Long.class, newLangId);
        return first.isEmpty() ? null : first.get(0);
    }

    /**
     * Deleting a language hard-deletes it together with its rows in every {@code *_langs} table and its
     * {@code lang_site} links (QA 2026-12-07, J2): rows left behind pointed at a missing Lang and the
     * Categories, Contents, Blogs, Sites, Languages and Module properties lists answered 500.
     * A language a site uses as its default is refused, since the site can't run without it.
     */
    @Override
    @org.springframework.web.bind.annotation.RequestMapping(
            value = {"/destroy/{id}", "/destroy"},
            method = {org.springframework.web.bind.annotation.RequestMethod.DELETE, org.springframework.web.bind.annotation.RequestMethod.POST}
    )
    public org.springframework.http.ResponseEntity<?> delete(
            @org.springframework.web.bind.annotation.PathVariable(required = false) Long id,
            @RequestParam(value = "id", required = false) Long queryId) {
        Long targetId = id != null ? id : queryId;
        if (targetId != null) {
            java.util.List<String> sites = jdbcTemplate.queryForList(
                    "SELECT name FROM sites WHERE lang_id = ?", String.class, targetId);
            if (!sites.isEmpty()) {
                return org.springframework.http.ResponseEntity.badRequest().body(Map.of("id", targetId, "success", false,
                        "message", "This language is the default language of " + String.join(", ", sites)
                                + ". Choose another default language for the site first."));
            }
        }
        // Child rows first (foreign keys on MySQL/PostgreSQL), all in one transaction: if the delete is refused
        // (rights, site access, not found) the child rows come back.
        return new org.springframework.transaction.support.TransactionTemplate(transactionManager).execute(tx -> {
            if (targetId != null) {
                removeLanguageRows(targetId);
            }
            org.springframework.http.ResponseEntity<?> response = super.delete(id, queryId);
            if (!response.getStatusCode().is2xxSuccessful()) {
                tx.setRollbackOnly();
            }
            return response;
        });
    }

    private void removeLanguageRows(Long langId) {
        java.util.List<Long> siteIds = jdbcTemplate.queryForList(
                "SELECT site_id FROM lang_site WHERE lang_id = ?", Long.class, langId);
        for (String table : langDataCopier.langTables()) {
            if (table != null && table.matches("[A-Za-z0-9_]+_langs")) {
                jdbcTemplate.update("DELETE FROM " + table + " WHERE lang_id = ?", langId);
            }
        }
        jdbcTemplate.update("DELETE FROM lang_site WHERE lang_id = ?", langId);
        for (Long siteId : siteIds) {
            jdbcTemplate.update("UPDATE sites SET lang_count = (SELECT COUNT(*) FROM lang_site WHERE site_id = ?) WHERE id = ?",
                    siteId, siteId);
        }
    }
}
