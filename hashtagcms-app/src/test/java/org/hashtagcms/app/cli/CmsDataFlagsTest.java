package org.hashtagcms.app.cli;

import org.hashtagcms.core.db.SqliteDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.ObjectMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** PHP's cms:exportdata / cms:importdata options: --tables, --exclude, --limit, --unique-columns, --check-existing, --update-domain. */
class CmsDataFlagsTest {

    @TempDir
    Path dir;

    private SqliteDataSource ds;
    private JdbcTemplate jdbc;
    private CmsDataCommands commands;

    @BeforeEach
    void setUp() {
        ds = new SqliteDataSource("jdbc:sqlite:" + dir.resolve("cms.db"));
        jdbc = new JdbcTemplate(ds);
        jdbc.execute("CREATE TABLE sites (id INTEGER PRIMARY KEY, name TEXT, domain TEXT)");
        jdbc.execute("CREATE TABLE roles (id INTEGER PRIMARY KEY, name TEXT)");
        jdbc.execute("CREATE TABLE notes (id INTEGER PRIMARY KEY, body TEXT)");
        jdbc.update("INSERT INTO sites VALUES (1, 'Main', 'old.test'), (2, 'Blog', 'blog.old.test')");
        jdbc.update("INSERT INTO roles VALUES (1, 'admin'), (2, 'editor'), (3, 'author')");
        jdbc.update("INSERT INTO notes VALUES (1, 'a')");
        commands = new CmsDataCommands(ds, new ObjectMapper());
    }

    private String export(String table, String tables, String exclude, int limit, Path out, String unique) {
        return commands.exportData(table, tables, exclude, limit, out.toString(), unique);
    }

    @Test
    void exportTakesTablesExcludeAndLimitAndWritesTheDuplicateColumns() throws Exception {
        Path out = dir.resolve("out");
        String msg = export("", "sites,roles,notes", "notes", 2, out, "{\"sites\":[\"name\"]}");

        assertThat(msg).contains("2 table(s)");
        assertThat(out.resolve("sites.json")).exists();
        assertThat(out.resolve("notes.json")).doesNotExist();
        List<?> roles = new ObjectMapper().readValue(out.resolve("roles.json").toFile(), List.class);
        assertThat(roles).hasSize(2);
        @SuppressWarnings("unchecked") Map<String, Object> unique = new ObjectMapper().readValue(out.resolve(CmsDataCommands.UNIQUE_COLUMNS_FILE).toFile(), Map.class);
        assertThat(unique).containsEntry("sites", List.of("name")).containsEntry("roles", List.of("name"));

        assertThat(export("", null, null, 0, dir.resolve("bad"), "{not json")).startsWith("Invalid JSON in --unique-columns");
    }

    @Test
    void importAFolderSkippingRowsAlreadyThereAndSettingTheDomain() {
        Path out = dir.resolve("out");
        export("", "sites,roles", null, 0, out, null);
        jdbc.update("DELETE FROM roles WHERE id = 3");
        ReflectionTestUtils.setField(commands, "appUrl", "https://www.example.com/hashtag-cms");

        String msg = commands.importData(out.toString(), null, true, true);

        assertThat(msg).contains("Imported 1 row(s) into 'roles', 2 already there.")
                .contains("Imported 0 row(s) into 'sites', 2 already there.")
                .contains("Set the domain of 2 site(s) to 'www.example.com'.");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM roles", Integer.class)).isEqualTo(3);
        assertThat(jdbc.queryForList("SELECT DISTINCT domain FROM sites", String.class)).containsExactly("www.example.com");
    }

    @Test
    void withoutCheckExistingADuplicateFailsAndUpdateDomainNeedsAUrl() throws Exception {
        Path out = dir.resolve("out");
        export("roles", null, null, 0, out, null);
        assertThat(commands.importData(out.resolve("roles.json").toString(), null, false, false))
                .startsWith("Import failed").contains("--check-existing");
        assertThat(commands.importData(out.resolve("roles.json").toString(), null, false, true))
                .contains("needs htcms.admin.app-url");
        assertThat(CmsDataCommands.hostOf("example.org")).isEqualTo("example.org");
        assertThat(Files.exists(out.resolve(CmsDataCommands.UNIQUE_COLUMNS_FILE))).isTrue();
    }
}
