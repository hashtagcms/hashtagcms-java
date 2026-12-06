package org.hashtagcms.app.install;

import org.hashtagcms.admin.service.LangDataCopier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;

import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Shared by {@code cms:language-install} and {@code cms:install --langs}: the Java
 * counterpart of PHP {@code CmsLanguageInstall}. For each ISO code it
 * <ol>
 *   <li>adds the {@code langs} row (when missing),</li>
 *   <li>links it to the site ({@code lang_site}),</li>
 *   <li>seeds every {@code *_langs} content table for the new language by copying the
 *       default language's rows (only tables where the language has no rows yet), so
 *       categories, pages, static content, countries and site text all exist in the new
 *       language, ready to be translated in the admin panel,</li>
 *   <li>refreshes {@code sites.lang_count}.</li>
 * </ol>
 * Then, as PHP does, the bundled translations ({@code classpath:db/seed/translations/<iso>/}, PHP's
 * {@code Database/Seeds/Translations}: Hindi and Chinese) replace the copied text, in the tables copied
 * just now only, so text already translated in the admin is never overwritten. Other languages stay a copy of
 * the default language's content.
 */
public class LanguageInstaller {

    /** iso -> {name, language_code, is_rtl}. */
    static final Map<String, String[]> KNOWN_LANGS = Map.ofEntries(
            Map.entry("en", new String[]{"English", "en", "0"}),
            Map.entry("fr", new String[]{"French", "fr", "0"}),
            Map.entry("de", new String[]{"German", "de", "0"}),
            Map.entry("es", new String[]{"Spanish", "es", "0"}),
            Map.entry("it", new String[]{"Italian", "it", "0"}),
            Map.entry("pt", new String[]{"Portuguese", "pt", "0"}),
            Map.entry("nl", new String[]{"Dutch", "nl", "0"}),
            Map.entry("ru", new String[]{"Russian", "ru", "0"}),
            Map.entry("zh", new String[]{"Chinese", "zh", "0"}),
            Map.entry("ja", new String[]{"Japanese", "ja", "0"}),
            Map.entry("ko", new String[]{"Korean", "ko", "0"}),
            Map.entry("hi", new String[]{"Hindi", "hi", "0"}),
            Map.entry("tr", new String[]{"Turkish", "tr", "0"}),
            Map.entry("pl", new String[]{"Polish", "pl", "0"}),
            Map.entry("ar", new String[]{"Arabic", "ar", "1"}),
            Map.entry("he", new String[]{"Hebrew", "he", "1"}),
            Map.entry("ur", new String[]{"Urdu", "ur", "1"}),
            Map.entry("fa", new String[]{"Persian", "fa", "1"}));

    private final JdbcTemplate jdbc;
    private final LangDataCopier copier;

    public LanguageInstaller(JdbcTemplate jdbc) {
        this(jdbc, new LangDataCopier(jdbc));
    }

    LanguageInstaller(JdbcTemplate jdbc, LangDataCopier copier) {
        this.jdbc = jdbc;
        this.copier = copier;
    }

    /** Parses {@code "fr, de,,AR"} into {@code [fr, de, ar]} (lower-cased, de-duplicated). */
    public static List<String> parse(String langs) {
        List<String> out = new ArrayList<>();
        if (langs == null) return out;
        for (String raw : langs.split(",")) {
            String iso = raw.trim().toLowerCase(Locale.ROOT);
            if (iso.matches("[a-z]{2,5}") && !out.contains(iso)) out.add(iso);
        }
        return out;
    }

    /** Installs the languages for {@code siteId} and returns a human-readable report. */
    public String install(List<String> isoCodes, long siteId) {
        StringBuilder out = new StringBuilder();
        int installed = 0, existing = 0, linked = 0, seededTables = 0;
        Long defaultLangId = defaultLangId();
        List<String> langTables = copier.langTables();
        for (String iso : isoCodes) {
            String[] meta = KNOWN_LANGS.getOrDefault(iso, new String[]{iso.toUpperCase(Locale.ROOT), iso, "0"});
            Long langId = findLangId(iso);
            if (langId == null) {
                langId = insertLang(iso, meta);
                installed++;
                out.append("  installed ").append(meta[0]).append(" (").append(iso).append(")\n");
            } else {
                existing++;
            }
            if (langId != null && !langSiteExists(siteId, langId)) {
                jdbc.update("INSERT INTO lang_site (site_id, lang_id, position, created_at, updated_at) "
                                + "VALUES (?,?, (SELECT p FROM (SELECT COALESCE(MAX(position),0)+1 AS p FROM lang_site WHERE site_id = ?) x), NOW(), NOW())",
                        siteId, langId, siteId);
                linked++;
            }
            if (langId != null && defaultLangId != null && !langId.equals(defaultLangId) && !langTables.isEmpty()) {
                List<String> copied = new ArrayList<>();
                for (Map<String, Object> r : copier.copyLangData(defaultLangId, langId, langTables)) {
                    if (Integer.valueOf(1).equals(r.get("status"))) {
                        seededTables++;
                        copied.add(String.valueOf(r.get("table")));
                    }
                }
                int translated = applyTranslations(iso, langId, copied);
                if (translated > 0) {
                    out.append("  ").append(translated).append(" rows translated into ").append(meta[0]).append('\n');
                }
            }
        }
        try {
            jdbc.update("UPDATE sites SET lang_count = (SELECT COUNT(*) FROM lang_site WHERE site_id = ?) WHERE id = ?", siteId, siteId);
        } catch (Exception ignored) {
            // lang_count is informational; never fail the install on it.
        }
        return out + "Languages: " + installed + " installed, " + existing + " already present; "
                + linked + " linked to site " + siteId + "; " + seededTables + " content table copies made.";
    }

    /** The language new content is copied from: {@code en} if present, else the first language. */
    Long defaultLangId() {
        Long en = findLangId("en");
        if (en != null) return en;
        List<Long> first = jdbc.queryForList("SELECT id FROM langs ORDER BY id ASC LIMIT 1", Long.class);
        return first.isEmpty() ? null : first.get(0);
    }

    private Long findLangId(String iso) {
        List<Long> ids = jdbc.queryForList("SELECT id FROM langs WHERE iso_code = ? LIMIT 1", Long.class, iso);
        return ids.isEmpty() ? null : ids.get(0);
    }

    private boolean langSiteExists(long siteId, long langId) {
        Long n = jdbc.queryForObject("SELECT COUNT(*) FROM lang_site WHERE site_id = ? AND lang_id = ?", Long.class, siteId, langId);
        return n != null && n > 0;
    }

    private Long insertLang(String iso, String[] meta) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO langs (name, iso_code, language_code, date_format_lite, date_format_full, "
                            + "is_rtl, created_at, updated_at) VALUES (?,?,?, 'Y-m-d','y-m-d H:i:s', ?, NOW(), NOW())",
                    new String[]{"id"});
            ps.setString(1, meta[0]);
            ps.setString(2, iso);
            ps.setString(3, meta[1]);
            ps.setInt(4, Integer.parseInt(meta[2]));
            return ps;
        }, keys);
        Number key = keys.getKey();
        return key != null ? key.longValue() : findLangId(iso);
    }

    /** Translation file -> {its {@code *_langs} table, the key column}. */
    static final Map<String, String[]> TRANSLATION_FILES = Map.of(
            "categories", new String[]{"category_langs", "category_id"},
            "countries", new String[]{"country_langs", "country_id"},
            "pages", new String[]{"page_langs", "page_id"},
            "sites", new String[]{"site_langs", "site_id"},
            "static_module_contents", new String[]{"static_module_content_langs", "static_module_content_id"});

    /**
     * Writes the bundled translations for {@code iso} over the rows just copied into {@code tables}.
     *
     * @return the number of rows changed
     */
    int applyTranslations(String iso, long langId, List<String> tables) {
        int changed = 0;
        for (Map.Entry<String, String[]> f : TRANSLATION_FILES.entrySet()) {
            String table = f.getValue()[0];
            String key = f.getValue()[1];
            if (!tables.contains(table)) continue;
            org.springframework.core.io.ClassPathResource res =
                    new org.springframework.core.io.ClassPathResource("db/seed/translations/" + iso + "/" + f.getKey() + ".json");
            if (!res.exists()) continue;
            List<Map<String, Object>> rows;
            try (java.io.InputStream in = res.getInputStream()) {
                rows = tools.jackson.databind.json.JsonMapper.builder().build()
                        .readValue(in, new tools.jackson.core.type.TypeReference<List<Map<String, Object>>>() {});
            } catch (Exception e) {
                continue;
            }
            // Column name -> SQL type, so a number written as text ('0') goes in as a number on PostgreSQL too.
            Map<String, Integer> columns = jdbc.query("SELECT * FROM " + table + " WHERE 1 = 0", rs -> {
                java.sql.ResultSetMetaData md = rs.getMetaData();
                Map<String, Integer> m = new java.util.HashMap<>();
                for (int i = 1; i <= md.getColumnCount(); i++) m.put(md.getColumnLabel(i).toLowerCase(Locale.ROOT), md.getColumnType(i));
                return m;
            });
            if (columns == null) continue;
            for (Map<String, Object> row : rows) {
                Object id = row.get(key);
                if (id == null) continue;
                List<String> cols = new ArrayList<>();
                List<Object> args = new ArrayList<>();
                for (Map.Entry<String, Object> c : row.entrySet()) {
                    String col = c.getKey();
                    if (col.equals(key) || col.equals("lang_id") || !columns.containsKey(col) || !col.matches("[a-z0-9_]+")) continue;
                    cols.add(col + " = ?");
                    args.add(asColumnType(c.getValue(), columns.get(col)));
                }
                if (cols.isEmpty()) continue;
                args.add(Long.valueOf(id.toString()));
                args.add(langId);
                changed += jdbc.update("UPDATE " + table + " SET " + String.join(", ", cols) + " WHERE " + key + " = ? AND lang_id = ?",
                        args.toArray());
            }
        }
        return changed;
    }

    private static Object asColumnType(Object value, int sqlType) {
        if (value == null) return null;
        switch (sqlType) {
            case java.sql.Types.TINYINT, java.sql.Types.SMALLINT, java.sql.Types.INTEGER, java.sql.Types.BIGINT, java.sql.Types.BIT, java.sql.Types.BOOLEAN -> {
                try {
                    return Long.valueOf(value.toString().trim());
                } catch (NumberFormatException e) {
                    return value;
                }
            }
            default -> {
                return value.toString();
            }
        }
    }
}
