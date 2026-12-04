package org.hashtagcms.admin.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Port of PHP {@code Lang::copyLangData} (non-queue branch) and {@code Lang::getOnlyLangTables}:
 * for each {@code *_langs} table, when the target language has no rows yet, copies the
 * source language's rows with {@code lang_id} switched to the target and fresh timestamps.
 */
@Slf4j
@Service
public class LangDataCopier {

    private final JdbcTemplate jdbcTemplate;

    public LangDataCopier(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Every {@code *_langs} table in the current schema (PHP: {@code Lang::getOnlyLangTables}). */
    public List<String> langTables() {
        try {
            return jdbcTemplate.query(
                    org.hashtagcms.core.db.SqlDialect.of(jdbcTemplate).listTablesSql(true),
                    (rs, rowNum) -> rs.getString(1), "%\\_langs");
        } catch (Exception e) {
            log.warn("Could not list *_langs tables: {}", e.getMessage());
            return List.of();
        }
    }

    /** Copies synchronously and returns one {@code {table, status, message}} entry per table. */
    public List<Map<String, Object>> copyLangData(Long sourceLangId, Long targetLangId, List<String> tables) {
        List<Map<String, Object>> data = new ArrayList<>();
        for (String table : tables) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("table", table);
            if (table == null || !table.matches("[A-Za-z0-9_]+_langs")) {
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
                List<String> cols = jdbcTemplate.query(
                        org.hashtagcms.core.db.SqlDialect.of(jdbcTemplate).listColumnsSql(),
                        (rs, rowNum) -> rs.getString(1), table).stream()
                        .filter(c -> !List.of("id", "created_at", "updated_at").contains(c))
                        .toList();
                if (cols.isEmpty() || !cols.contains("lang_id")) {
                    entry.put("status", 0);
                    entry.put("message", "Not a language table (no lang_id)");
                    data.add(entry);
                    continue;
                }
                // PostgreSQL types a bare ? in a select list as text, which a bigint lang_id rejects.
                String langParam = org.hashtagcms.core.db.SqlDialect.of(jdbcTemplate).isPostgres()
                        ? "CAST(? AS bigint)" : "?";
                StringBuilder select = new StringBuilder("SELECT ");
                for (int i = 0; i < cols.size(); i++) {
                    if (i > 0) select.append(", ");
                    select.append("lang_id".equals(cols.get(i)) ? langParam + " AS lang_id" : cols.get(i));
                }
                select.append(", NOW() AS created_at, NOW() AS updated_at FROM ").append(table).append(" WHERE lang_id = ?");
                String sql = "INSERT INTO " + table + " (" + String.join(",", cols) + ", created_at, updated_at) " + select;
                int affected = jdbcTemplate.update(sql, targetLangId, sourceLangId);
                entry.put("status", affected == 0 ? 0 : 1);
                entry.put("message", affected == 0 ? "There is some error while copying content." : table + " has been copied.");
            } catch (Exception e) {
                log.warn("Copying {} from lang {} to {} failed: {}", table, sourceLangId, targetLangId, e.getMessage());
                entry.put("status", 0);
                entry.put("message", "There is some error while copying content.");
            }
            data.add(entry);
        }
        return data;
    }
}
