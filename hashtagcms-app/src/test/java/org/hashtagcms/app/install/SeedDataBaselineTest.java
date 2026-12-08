package org.hashtagcms.app.install;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import tools.jackson.databind.ObjectMapper;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Static check of what {@code cms:install} does on a fresh database: every bundled
 * {@code db/seed/<table>.json} must target a table created by {@code V1__baseline.sql},
 * and every key in its rows must be a column of that table (an unknown key would make the
 * seed INSERT fail for the whole table).
 */
class SeedDataBaselineTest {

    private static final Pattern CREATE = Pattern.compile("CREATE TABLE (?:IF NOT EXISTS )?`([A-Za-z0-9_]+)` \\((.*?)\\n\\)", Pattern.DOTALL);
    private static final Pattern COLUMN = Pattern.compile("^\\s*`([A-Za-z0-9_]+)`", Pattern.MULTILINE);

    static Map<String, Set<String>> baselineTables() throws Exception {
        Resource[] baseline = new PathMatchingResourcePatternResolver().getResources("classpath*:db/hashtagcms/mysql/V1__baseline.sql");
        assertThat(baseline).as("V1__baseline.sql on the classpath").isNotEmpty();
        String sql;
        try (InputStream in = baseline[0].getInputStream()) {
            sql = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        Map<String, Set<String>> tables = new HashMap<>();
        Matcher m = CREATE.matcher(sql);
        while (m.find()) {
            Set<String> cols = new HashSet<>();
            Matcher c = COLUMN.matcher(m.group(2));
            while (c.find()) cols.add(c.group(1));
            tables.put(m.group(1), cols);
        }
        return tables;
    }

    @Test
    void baselineCreatesTheCoreTables() throws Exception {
        assertThat(baselineTables()).containsKeys("users", "sites", "langs", "categories", "pages", "modules", "lang_site");
    }

    @Test
    void everySeedFileMatchesABaselineTableAndItsColumns() throws Exception {
        Map<String, Set<String>> tables = baselineTables();
        Resource[] seeds = new PathMatchingResourcePatternResolver().getResources("classpath*:db/seed/*.json");
        assertThat(seeds).as("bundled seed files").isNotEmpty();
        ObjectMapper mapper = new ObjectMapper();
        List<String> problems = new ArrayList<>();
        for (Resource seed : seeds) {
            String table = Objects.requireNonNull(seed.getFilename()).replaceFirst("\\.json$", "");
            Set<String> cols = tables.get(table);
            if (cols == null) {
                problems.add(table + ": no such table in V1__baseline.sql");
                continue;
            }
            List<Map<String, Object>> rows;
            try (InputStream in = seed.getInputStream()) {
                rows = mapper.readValue(in, mapper.getTypeFactory().constructCollectionType(List.class, Map.class));
            }
            for (Map<String, Object> row : rows) {
                for (String key : row.keySet()) {
                    if (!cols.contains(key)) problems.add(table + "." + key + ": not a column");
                }
            }
        }
        assertThat(problems).isEmpty();
    }
}
