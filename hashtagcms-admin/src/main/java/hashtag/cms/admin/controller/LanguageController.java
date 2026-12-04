package hashtag.cms.admin.controller;

import hashtag.cms.admin.cmsmodel.LangWrapper;
import hashtag.cms.admin.util.HashtagCmsValidator;
import hashtag.cms.common.web.HashtagAdminController;
import hashtag.cms.admin.service.ViewRenderer;
import hashtag.cms.core.model.Lang;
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
    @Autowired private hashtag.cms.core.repo.jparepos.LangRepository langRepository;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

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
     * <p>PHP dispatches this to a queue ({@code copyLangData(..., isQueue=true)}); with
     * no queue configured here it runs synchronously (the non-queue branch of
     * {@code copyLangData}), which is the operation the queued job performs.</p>
     */
    @PostMapping("/translateNow")
    @org.springframework.web.bind.annotation.ResponseBody
    public org.springframework.http.ResponseEntity<?> translateNow(@RequestParam Map<String, Object> request) {
        var validation = validator.validate(request, Map.of(
                "sourceLang", "required",
                "targetLang", "required",
                "tables", "required"
        ));
        if (validation.fails()) {
            return org.springframework.http.ResponseEntity.badRequest().body(Map.of("errors", validation.getErrors()));
        }

        Long sourceLang = Long.valueOf(String.valueOf(request.get("sourceLang")).trim());
        Long targetLang = Long.valueOf(String.valueOf(request.get("targetLang")).trim());

        // tables may arrive as repeated params (Map keeps first) — read all raw values.
        java.util.List<String> tables = new java.util.ArrayList<>();
        try {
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

        java.util.List<Map<String, Object>> messages = copyLangData(sourceLang, targetLang, tables);
        return org.springframework.http.ResponseEntity.ok(Map.of("isSaved", 1, "message", messages));
    }

    /**
     * All {@code *_langs} tables that have a base table (PHP: {@code Lang::getAllLangTables}).
     * Returned as {@code {name, baseTable}} maps for the copier's table picker.
     */
    private java.util.List<Map<String, Object>> getAllLangTables() {
        java.util.List<Map<String, Object>> result = new java.util.ArrayList<>();
        try {
            java.util.List<String> tables = jdbcTemplate.query(
                    "SELECT table_name FROM information_schema.tables " +
                    "WHERE table_schema = DATABASE() AND table_name LIKE '%\\_langs' ORDER BY table_name",
                    (rs, rowNum) -> rs.getString(1));
            for (String t : tables) {
                Map<String, Object> m = new java.util.LinkedHashMap<>();
                m.put("name", t);
                m.put("baseTable", t.substring(0, t.length() - "_langs".length()));
                result.add(m);
            }
        } catch (Exception ignored) {}
        return result;
    }

    /**
     * Synchronous port of PHP {@code Lang::copyLangData} (non-queue branch): for each
     * table, if the target language has no rows, copy the source language's rows with
     * {@code lang_id} switched to the target and fresh timestamps ({@code id} dropped).
     */
    private java.util.List<Map<String, Object>> copyLangData(Long sourceLangId, Long targetLangId, java.util.List<String> tables) {
        java.util.List<Map<String, Object>> data = new java.util.ArrayList<>();
        for (String table : tables) {
            Map<String, Object> entry = new java.util.LinkedHashMap<>();
            entry.put("table", table);
            if (!table.matches("[A-Za-z0-9_]+_langs")) {
                entry.put("status", 0);
                entry.put("message", "Invalid table");
                data.add(entry);
                continue;
            }
            try {
                Long targetCount = jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM " + table + " WHERE lang_id = ?", Long.class, targetLangId);
                if (targetCount != null && targetCount > 0) {
                    entry.put("status", 0);
                    entry.put("message", "Target language is already there. Unable to copy");
                    data.add(entry);
                    continue;
                }
                // Copyable columns: everything except the PK and audit timestamps (set fresh).
                java.util.List<String> cols = jdbcTemplate.query(
                        "SELECT column_name FROM information_schema.columns " +
                        "WHERE table_schema = DATABASE() AND table_name = ? " +
                        "AND column_name NOT IN ('id','created_at','updated_at') ORDER BY ordinal_position",
                        (rs, rowNum) -> rs.getString(1), table);
                if (cols.isEmpty() || !cols.contains("lang_id")) {
                    entry.put("status", 0);
                    entry.put("message", "Not a language table (no lang_id)");
                    data.add(entry);
                    continue;
                }
                String colList = String.join(",", cols);
                // Insert copies in one statement: select source rows, override lang_id + timestamps.
                StringBuilder select = new StringBuilder("SELECT ");
                for (int i = 0; i < cols.size(); i++) {
                    if (i > 0) select.append(", ");
                    select.append("lang_id".equals(cols.get(i)) ? "? AS lang_id" : cols.get(i));
                }
                select.append(", NOW() AS created_at, NOW() AS updated_at FROM ").append(table).append(" WHERE lang_id = ?");
                String sql = "INSERT INTO " + table + " (" + colList + ", created_at, updated_at) " + select;
                int affected = jdbcTemplate.update(sql, targetLangId, sourceLangId);
                entry.put("status", affected == 0 ? 0 : 1);
                entry.put("message", affected == 0 ? "There is some error while copying content." : table + " has been copied.");
            } catch (Exception e) {
                entry.put("status", 0);
                entry.put("message", "There is some error while copying content.");
            }
            data.add(entry);
        }
        return data;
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

        return saveEntityData(request, saveData, model);
    }
}
