package org.hashtagcms.core.repo.helper;

import org.hashtagcms.core.db.CmsMigrations;
import org.hashtagcms.core.db.SqliteDataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * QA 2026-12-07 (J1): a lang row written with a java.util.Date was stored by SQLite as
 * "Mon Dec 07 02:22:28 UTC 2026", and every new category, page, blog, static module or module property then
 * failed to open in edit. Raw rows now bind dates as Timestamps.
 */
class CmsPivotSyncHandlerDatesTest {

    @TempDir
    Path dir;

    @Test
    void rawRowsWithJavaDatesReadBackAsTimestampsOnSqlite() {
        SqliteDataSource ds = new SqliteDataSource("jdbc:sqlite:" + dir.resolve("cms.db"));
        CmsMigrations.flyway(ds).migrate();
        JdbcTemplate jdbc = new JdbcTemplate(ds);
        CmsPivotSyncHandler handler = new CmsPivotSyncHandler();
        ReflectionTestUtils.setField(handler, "jdbcTemplate", jdbc);
        ReflectionTestUtils.setField(handler, "namedParameterJdbcTemplate", new NamedParameterJdbcTemplate(jdbc));
        ReflectionTestUtils.setField(handler, "sqlQueryBuilder", new SqlQueryBuilder());

        Map<String, Object> row = new HashMap<>();
        row.put("name", "English");
        row.put("iso_code", "en");
        row.put("language_code", "en");
        row.put("created_at", new Date());
        row.put("updated_at", LocalDateTime.now());
        handler.insertRaw("langs", row);

        Map<String, Object> saved = jdbc.queryForMap("SELECT created_at, updated_at, typeof(created_at) AS t FROM langs WHERE iso_code = 'en'");
        assertThat(saved.get("created_at")).isInstanceOf(Timestamp.class);
        assertThat(saved.get("updated_at")).isInstanceOf(Timestamp.class);
        assertThat(String.valueOf(jdbc.queryForObject("SELECT created_at FROM langs WHERE iso_code = 'en'", String.class)))
                .doesNotContain("UTC").matches("\\d{4}-\\d{2}-\\d{2}.*");

        Map<String, Object> update = new HashMap<>();
        update.put("iso_code", "en");
        update.put("updated_at", new Date());
        handler.updateRaw("langs", update, List.of("iso_code"));
        assertThat(jdbc.queryForObject("SELECT updated_at FROM langs WHERE iso_code = 'en'", String.class))
                .doesNotContain("UTC");
    }
}
