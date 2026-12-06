package org.hashtagcms.core.db;

import org.hashtagcms.core.exceptions.QueryExecutionException;
import org.hashtagcms.core.repo.GenericQueryRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** htcms.datasources.<name>: a module's Description picks the database its query runs on. */
class NamedDataSourcesTest {

    @TempDir
    Path dir;

    private NamedDataSources sources;
    private final GenericQueryRepository repository = new GenericQueryRepository();

    @BeforeEach
    void setUp() {
        String url = "jdbc:sqlite:" + dir.resolve("reports.db");
        JdbcTemplate setup = new JdbcTemplate(new org.sqlite.SQLiteDataSource());
        ((org.sqlite.SQLiteDataSource) setup.getDataSource()).setUrl(url);
        setup.execute("CREATE TABLE visits (page TEXT, total INTEGER)");
        setup.update("INSERT INTO visits VALUES ('home', 42), ('blog', 7)");

        // Bound the way Spring binds application properties, so the property names are checked too.
        NamedDataSourceProperties props = new Binder(new MapConfigurationPropertySource(Map.of(
                "htcms.datasources.reports.url", url,
                "htcms.datasources.reports.maximum-pool-size", "2")))
                .bind("htcms", NamedDataSourceProperties.class).get();
        sources = new NamedDataSources(props);
        ReflectionTestUtils.setField(repository, "namedDataSources", sources);
    }

    @AfterEach
    void tearDown() {
        sources.destroy();
    }

    @Test
    void descriptionNamesADeclaredDatabaseOnly() {
        assertThat(sources.connectionFor("reports")).contains("reports");
        assertThat(sources.connectionFor("  reports ")).contains("reports");
        assertThat(sources.connectionFor("Top 5 pages this week")).isEmpty();
        assertThat(sources.connectionFor("crm")).isEmpty();
        assertThat(sources.connectionFor("")).isEmpty();
        assertThat(sources.connectionFor(null)).isEmpty();
    }

    @Test
    void runsTheQueryOnTheNamedDatabaseWithBoundParameters() {
        List<Map<String, Object>> rows = repository.runQuery(
                "SELECT page, total FROM visits\nWHERE total > :min ORDER BY total DESC",
                Map.of("min", 10, "unused", "x"), "reports");

        assertThat(rows).hasSize(1);
        assertThat(rows.getFirst()).containsEntry("page", "home");
        assertThat(((Number) rows.getFirst().get("total")).intValue()).isEqualTo(42);
    }

    @Test
    void theConnectionIsReadOnly() {
        assertThatThrownBy(() -> repository.runQuery("DELETE FROM visits", Map.of(), "reports"))
                .isInstanceOf(QueryExecutionException.class);
        assertThat(repository.runQuery("SELECT COUNT(*) AS n FROM visits", Map.of(), "reports").getFirst())
                .extractingByKey("n").satisfies(n -> assertThat(((Number) n).intValue()).isEqualTo(2));
    }

    @Test
    void anUndeclaredNameIsRefused() {
        assertThatThrownBy(() -> sources.get("crm")).isInstanceOf(IllegalArgumentException.class);
    }
}
