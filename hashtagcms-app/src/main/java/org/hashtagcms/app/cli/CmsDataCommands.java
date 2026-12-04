package org.hashtagcms.app.cli;

import tools.jackson.databind.ObjectMapper;
import org.hashtagcms.app.install.SeedLoader;
import org.hashtagcms.core.db.SqlDialect;
import org.springframework.shell.core.command.annotation.Argument;
import org.springframework.shell.core.command.annotation.Command;
import org.springframework.shell.core.command.annotation.Option;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Data/ops CLI commands. {@code cms:validation}, {@code cms:exportdata} and
 * {@code cms:importdata} are implemented here against the live database via JDBC
 * (schema-agnostic). {@code cms:register-modules-from-view-folder} registers theme
 * templates as modules, and {@code cms:language-install} adds languages via
 * {@link org.hashtagcms.app.install.LanguageInstaller}.
 */
@Component
public class CmsDataCommands {

    private final DataSource dataSource;
    private final ObjectMapper objectMapper;

    public CmsDataCommands(DataSource dataSource, ObjectMapper objectMapper) {
        this.dataSource = dataSource;
        this.objectMapper = objectMapper;
    }

    @Command(name = "cms:validation", description = "[#CMS]: Output the columns of a table (to build validators)", group = "HashtagCMS")
    public String validation(@Argument(index = 0, description = "Table name, e.g. users") String table) {
        if (!isSafeIdentifier(table)) {
            return "Invalid table name.";
        }
        StringBuilder out = new StringBuilder("Columns of '").append(table).append("':\n");
        try (Connection c = dataSource.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT * FROM " + table + " WHERE 1=0");
             ResultSet rs = ps.executeQuery()) {
            ResultSetMetaData md = rs.getMetaData();
            for (int i = 1; i <= md.getColumnCount(); i++) {
                out.append(String.format("  %-30s %-15s %s%n",
                        md.getColumnName(i),
                        md.getColumnTypeName(i),
                        md.isNullable(i) == ResultSetMetaData.columnNoNulls ? "NOT NULL" : "nullable"));
            }
        } catch (Exception e) {
            return "Failed to read columns: " + e.getMessage();
        }
        return out.toString();
    }

    @Command(name = "cms:exportdata", description = "[#CMS]: Export a table's rows to a JSON file ('all' = every table)", group = "HashtagCMS")
    public String exportData(
            @Argument(index = 0, description = "Table name, or 'all' for every base table") String table,
            @Option(longName = "output", description = "Output directory", defaultValue = "export") String output) {
        if (table == null || table.isBlank()) {
            return "Usage: ./htcms cms:exportdata <table|all> [--output dir]";
        }
        try {
            Path dir = Path.of(output);
            Files.createDirectories(dir);
            if ("all".equalsIgnoreCase(table) || "*".equals(table)) {
                int tables = 0, rows = 0;
                for (String t : listBaseTables()) {
                    rows += exportOne(t, dir);
                    tables++;
                }
                return "Exported " + tables + " table(s), " + rows + " row(s) total to " + dir.toAbsolutePath();
            }
            if (!isSafeIdentifier(table)) {
                return "Invalid table name.";
            }
            int n = exportOne(table, dir);
            return "Exported " + n + " row(s) from '" + table + "' to " + dir.resolve(table + ".json").toAbsolutePath();
        } catch (Exception e) {
            return "Export failed: " + e.getMessage();
        }
    }

    /** Export one table to {dir}/{table}.json; returns the row count. */
    private int exportOne(String table, Path dir) throws Exception {
        List<Map<String, Object>> rows = new ArrayList<>();
        try (Connection c = dataSource.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT * FROM " + table);
             ResultSet rs = ps.executeQuery()) {
            ResultSetMetaData md = rs.getMetaData();
            int cols = md.getColumnCount();
            while (rs.next()) {
                Map<String, Object> row = new LinkedHashMap<>();
                for (int i = 1; i <= cols; i++) {
                    int type = md.getColumnType(i);
                    // Store temporal columns as their MySQL string form ('yyyy-MM-dd HH:mm:ss')
                    // so re-inserting them via setObject is lossless and driver-friendly.
                    Object val = switch (type) {
                        case java.sql.Types.TIMESTAMP, java.sql.Types.TIMESTAMP_WITH_TIMEZONE,
                             java.sql.Types.DATE, java.sql.Types.TIME -> rs.getString(i);
                        default -> rs.getObject(i);
                    };
                    row.put(md.getColumnLabel(i), val);
                }
                rows.add(row);
            }
        }
        objectMapper.writerWithDefaultPrettyPrinter().writeValue(dir.resolve(table + ".json").toFile(), rows);
        return rows.size();
    }

    /** Base tables in the current schema (excludes the Flyway history table). */
    private List<String> listBaseTables() throws Exception {
        List<String> tables = new ArrayList<>();
        try (Connection c = dataSource.getConnection();
             PreparedStatement ps = c.prepareStatement(SqlDialect.of(c).listTablesSql(false));
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                tables.add(rs.getString(1));
            }
        }
        return tables;
    }

    @Command(name = "cms:importdata", description = "[#CMS]: Import rows from a JSON file into a table", group = "HashtagCMS")
    public String importData(
            @Argument(index = 0, description = "Path to the JSON file produced by cms:exportdata") String file,
            @Option(longName = "table", description = "Target table (defaults to the file's base name)") String table) {
        if (file == null || file.isBlank()) {
            return "Usage: ./htcms cms:importdata <file.json> [--table name]";
        }
        Path path = Path.of(file);
        if (!Files.exists(path)) {
            return "File not found: " + path.toAbsolutePath();
        }
        String target = (table != null && !table.isBlank())
                ? table
                : path.getFileName().toString().replaceFirst("\\.json$", "");
        if (!isSafeIdentifier(target)) {
            return "Invalid target table name: " + target;
        }
        try {
            List<Map<String, Object>> rows = objectMapper.readValue(path.toFile(),
                    objectMapper.getTypeFactory().constructCollectionType(List.class, Map.class));
            if (rows.isEmpty()) {
                return "No rows to import.";
            }
            int inserted = new SeedLoader(dataSource, objectMapper).importRows(target, rows);
            return "Imported " + inserted + " row(s) into '" + target + "'.";
        } catch (Exception e) {
            return "Import failed: " + e.getMessage()
                    + " (rows with existing primary keys will conflict — clear the table or export a subset).";
        }
    }

    private static final java.util.Set<String> SKIP_FOLDERS =
            java.util.Set.of("auth", "_layout_", "_services_", "example", "fragments");

    @Command(name = "cms:register-modules-from-view-folder", description = "[#CMS]: Scan a theme view folder and register each template as a Frontend Module", group = "HashtagCMS")
    public String registerModules(
            @Option(longName = "path", description = "Directory of frontend templates to scan", defaultValue = "hashtagcms-frontend/src/main/resources/templates/views/fe/modern") String path,
            @Option(longName = "site-id", description = "Site id to register modules for", defaultValue = "1") long siteId) {
        Path base = Path.of(path);
        if (!Files.isDirectory(base)) {
            return "Directory not found: " + base.toAbsolutePath();
        }
        int created = 0, skipped = 0;
        StringBuilder log = new StringBuilder();
        String insert = "INSERT INTO modules (site_id, alias, name, view_name, data_type, method_type, "
                + "is_mandatory, individual_cache, live_edit, shared, is_seo_module, created_at, updated_at) "
                + "VALUES (?,?,?,?, 'Custom','GET', 0,0,1,0,0, NOW(), NOW())";
        try (java.util.stream.Stream<Path> walk = Files.walk(base);
             Connection c = dataSource.getConnection()) {
            List<Path> files = walk.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().endsWith(".html"))
                    .toList();
            for (Path f : files) {
                String rel = base.relativize(f).toString().replace(java.io.File.separatorChar, '/');
                boolean skip = false;
                for (String part : rel.split("/")) {
                    if (SKIP_FOLDERS.contains(part)) {
                        skip = true;
                        break;
                    }
                }
                if (skip) {
                    continue;
                }
                String viewName = rel.substring(0, rel.length() - ".html".length());
                String bare = viewName.toUpperCase(java.util.Locale.ROOT).replace('/', '_').replace('-', '_');
                String alias = "MODULE_" + bare;
                String name = titleCase(viewName.replace('/', ' ').replace('_', ' ').replace('-', ' '));
                if (moduleExists(c, siteId, alias, bare)) {
                    skipped++;
                    continue;
                }
                try (PreparedStatement ps = c.prepareStatement(insert)) {
                    ps.setLong(1, siteId);
                    ps.setString(2, alias);
                    ps.setString(3, name);
                    ps.setString(4, viewName);
                    ps.executeUpdate();
                }
                created++;
                log.append("  registered ").append(name).append(" [").append(alias).append("] -> ").append(viewName).append('\n');
            }
        } catch (Exception e) {
            return "Failed: " + e.getMessage();
        }
        return log + "Registered " + created + " module(s), skipped " + skipped + " already-existing, for site " + siteId + ".";
    }

    private boolean moduleExists(Connection c, long siteId, String alias, String aliasNoPrefix) throws Exception {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT COUNT(*) FROM modules WHERE site_id = ? AND alias IN (?, ?)")) {
            ps.setLong(1, siteId);
            ps.setString(2, alias);
            ps.setString(3, aliasNoPrefix);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getLong(1) > 0;
            }
        }
    }

    private static String titleCase(String s) {
        StringBuilder sb = new StringBuilder();
        boolean cap = true;
        for (char ch : s.toCharArray()) {
            if (Character.isWhitespace(ch)) {
                cap = true;
                sb.append(ch);
            } else if (cap) {
                sb.append(Character.toUpperCase(ch));
                cap = false;
            } else {
                sb.append(ch);
            }
        }
        return sb.toString().trim();
    }

    @Command(name = "cms:language-install", description = "[#CMS]: Install additional languages (langs, site link, *_langs content)", group = "HashtagCMS")
    public String languageInstall(
            @Argument(index = 0, description = "Comma-separated ISO codes, e.g. fr,de,ar") String langs,
            @Option(longName = "langs", description = "Same as the argument (PHP: --langs=)") String langsOption,
            @Option(longName = "site-id", description = "Site id to link the languages to", defaultValue = "1") long siteId) {
        String requested = (langs != null && !langs.isBlank()) ? langs : langsOption;
        List<String> isoCodes = org.hashtagcms.app.install.LanguageInstaller.parse(requested);
        if (isoCodes.isEmpty()) {
            return "Please provide at least one language ISO code, e.g. ./htcms cms:language-install fr,de";
        }
        try {
            return new org.hashtagcms.app.install.LanguageInstaller(new org.springframework.jdbc.core.JdbcTemplate(dataSource))
                    .install(isoCodes, siteId);
        } catch (Exception e) {
            return "Failed: " + e.getMessage();
        }
    }

    private static boolean isSafeIdentifier(String s) {
        return s != null && s.matches("[A-Za-z0-9_]+");
    }
}
