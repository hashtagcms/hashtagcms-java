package org.hashtagcms.app.cli;

import tools.jackson.databind.ObjectMapper;
import org.hashtagcms.core.install.SeedLoader;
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
 * {@link org.hashtagcms.core.install.LanguageInstaller}.
 */
@Component
public class CmsDataCommands {

    private final DataSource dataSource;
    private final ObjectMapper objectMapper;

    public CmsDataCommands(DataSource dataSource, ObjectMapper objectMapper) {
        this.dataSource = dataSource;
        this.objectMapper = objectMapper;
    }

    @Command(name = "cms:validation", description = "[#CMS]: Output validation rules from a table (and its _langs table)", group = "HashtagCMS")
    public String validation(@Argument(index = 0, description = "Table name, e.g. countries") String table) {
        if (!isSafeIdentifier(table)) {
            return "Invalid table name.";
        }
        TableScaffold scaffold;
        try {
            scaffold = new TableScaffold(table, t -> TableSchema.read(dataSource, t), CmsGeneratorCommands::classExists);
        } catch (Exception e) {
            return "Failed to read columns: " + e.getMessage();
        }
        if (!scaffold.exists()) {
            return "No table " + table + " in the database.";
        }
        StringBuilder out = new StringBuilder("Columns of '").append(table).append("':\n");
        for (TableSchema.Column c : scaffold.columns) {
            out.append(String.format("  %-30s %-15s %s%n", c.name(), c.typeName(), c.nullable() ? "nullable" : "NOT NULL"));
        }
        // PHP prints the rules for the form (lang_* for the _langs table), ready to paste.
        out.append("\nRules:\n").append(TableScaffold.ruleEntries(scaffold.rules(), "    ")).append('\n');
        return out.toString();
    }

    /** Written next to the exported files: per table, the columns {@code cms:importdata --check-existing} matches on. */
    static final String UNIQUE_COLUMNS_FILE = "_unique_columns.json";

    /** PHP ExportDatabaseData's defaults for the duplicate check. */
    static final Map<String, List<String>> DEFAULT_UNIQUE_COLUMNS = Map.of(
            "users", List.of("email"),
            "roles", List.of("name"),
            "permissions", List.of("name"),
            "countries", List.of("code"),
            "languages", List.of("code"),
            "country_langs", List.of("country_id", "lang_id"),
            "category_langs", List.of("category_id", "lang_id"),
            "sites", List.of("domain"),
            "currencies", List.of("code"));

    /** {@code htcms.data.parallel} (default true): export several tables at once (not on SQLite). */
    @org.springframework.beans.factory.annotation.Value("${htcms.data.parallel:true}")
    private boolean parallel = true;

    /** {@code htcms.data.parallel-tasks} (default 4): tables exported at once. */
    @org.springframework.beans.factory.annotation.Value("${htcms.data.parallel-tasks:4}")
    private int parallelTasks = 4;

    /** APP_URL's counterpart, for {@code cms:importdata --update-domain}. */
    @org.springframework.beans.factory.annotation.Value("${htcms.admin.app-url:${APP_URL:}}")
    private String appUrl = "";

    @Command(name = "cms:exportdata", description = "[#CMS]: Export tables' rows to JSON files (default: every table)", group = "HashtagCMS")
    public String exportData(
            @Argument(index = 0, description = "Table name, or 'all' for every base table (default all)", defaultValue = "") String table,
            @Option(longName = "tables", description = "Comma-separated tables to export (PHP --tables)") String tablesOption,
            @Option(longName = "exclude", description = "Comma-separated tables to leave out") String exclude,
            @Option(longName = "limit", description = "Most rows per table (default all)", defaultValue = "0") int limit,
            @Option(longName = "output", description = "Output directory", defaultValue = "export") String output,
            @Option(longName = "unique-columns", description = "JSON of table to the columns used to spot duplicates on import, e.g. {\"users\":[\"email\"]}") String uniqueColumnsJson) {
        try {
            List<String> chosen = new ArrayList<>(csv(tablesOption));
            if (table != null && !table.isBlank() && !"all".equalsIgnoreCase(table) && !"*".equals(table)) {
                chosen.add(table.trim());
            }
            if (chosen.isEmpty()) {
                chosen = listBaseTables();
            }
            List<String> excluded = csv(exclude);
            chosen = chosen.stream().distinct().filter(t -> !excluded.contains(t)).toList();
            for (String t : chosen) {
                if (!isSafeIdentifier(t)) {
                    return "Invalid table name: " + t;
                }
            }
            Map<String, List<String>> uniqueOption = Map.of();
            if (uniqueColumnsJson != null && !uniqueColumnsJson.isBlank()) {
                try {
                    uniqueOption = objectMapper.readValue(uniqueColumnsJson, objectMapper.getTypeFactory()
                            .constructMapType(Map.class, objectMapper.getTypeFactory().constructType(String.class),
                                    objectMapper.getTypeFactory().constructCollectionType(List.class, String.class)));
                } catch (Exception e) {
                    return "Invalid JSON in --unique-columns: " + e.getMessage();
                }
            }
            Path dir = Path.of(output);
            Files.createDirectories(dir);
            int rows = 0;
            Map<String, List<String>> unique = new LinkedHashMap<>();
            // One file per table, so tables can be read side by side (one after the other on SQLite).
            boolean together = parallel && !SqlDialect.of(dataSource).isSqlite();
            int max = Math.max(0, limit);
            List<java.util.concurrent.Callable<Integer>> tasks = chosen.stream()
                    .map(t -> (java.util.concurrent.Callable<Integer>) () -> exportOne(t, dir, max))
                    .toList();
            var exported = org.hashtagcms.support.concurrent.ParallelTasks.runAll(tasks, together, parallelTasks);
            for (int i = 0; i < chosen.size(); i++) {
                String t = chosen.get(i);
                rows += exported.get(i).get();
                unique.put(t, uniqueOption.getOrDefault(t, DEFAULT_UNIQUE_COLUMNS.getOrDefault(t, guessUniqueColumns(t))));
            }
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(dir.resolve(UNIQUE_COLUMNS_FILE).toFile(), unique);
            if (chosen.size() == 1) {
                return "Exported " + rows + " row(s) from '" + chosen.getFirst() + "' to "
                        + dir.resolve(chosen.getFirst() + ".json").toAbsolutePath();
            }
            return "Exported " + chosen.size() + " table(s), " + rows + " row(s) total to " + dir.toAbsolutePath();
        } catch (Exception e) {
            return "Export failed: " + e.getMessage();
        }
    }

    /** Export one table to {dir}/{table}.json, at most {@code limit} rows (0 = all); returns the row count. */
    private int exportOne(String table, Path dir, int limit) throws Exception {
        List<Map<String, Object>> rows = new ArrayList<>();
        try (Connection c = dataSource.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT * FROM " + table)) {
            if (limit > 0) {
                ps.setMaxRows(limit);
            }
            try (ResultSet rs = ps.executeQuery()) {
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
        }
        objectMapper.writerWithDefaultPrettyPrinter().writeValue(dir.resolve(table + ".json").toFile(), rows);
        return rows.size();
    }

    /** PHP guessUniqueColumns: id, else a common unique name, else the *_id columns. */
    private List<String> guessUniqueColumns(String table) throws Exception {
        List<String> columns = new ArrayList<>();
        try (Connection c = dataSource.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT * FROM " + table + " WHERE 1=0");
             ResultSet rs = ps.executeQuery()) {
            ResultSetMetaData md = rs.getMetaData();
            for (int i = 1; i <= md.getColumnCount(); i++) {
                columns.add(md.getColumnName(i).toLowerCase(java.util.Locale.ROOT));
            }
        }
        if (columns.contains("id")) {
            return List.of("id");
        }
        for (String common : List.of("email", "username", "code", "slug", "uuid")) {
            if (columns.contains(common)) {
                return List.of(common);
            }
        }
        return columns.stream().filter(col -> col.endsWith("_id")).toList();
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

    @Command(name = "cms:importdata", description = "[#CMS]: Import rows from a JSON file, or every file in an export folder", group = "HashtagCMS")
    public String importData(
            @Argument(index = 0, description = "A JSON file from cms:exportdata, or the folder it wrote") String file,
            @Option(longName = "table", description = "Target table for a single file (defaults to the file's base name)") String table,
            @Option(longName = "check-existing", description = "Skip rows already in the table (matched on _unique_columns.json, else id)", defaultValue = "false") boolean checkExisting,
            @Option(longName = "update-domain", description = "Set every site's domain to the host of htcms.admin.app-url (APP_URL)", defaultValue = "false") boolean updateDomain) {
        if (file == null || file.isBlank()) {
            return "Usage: ./htcms cms:importdata <file.json|folder> [--table name] [--check-existing] [--update-domain]";
        }
        Path path = Path.of(file);
        if (!Files.exists(path)) {
            return "File not found: " + path.toAbsolutePath();
        }
        boolean folder = Files.isDirectory(path);
        if (folder && table != null && !table.isBlank()) {
            return "--table only works with a single file.";
        }
        String domain = null;
        if (updateDomain) {
            domain = hostOf(appUrl);
            if (domain == null) {
                return "--update-domain needs htcms.admin.app-url (or APP_URL) set to the site's URL.";
            }
        }
        try {
            Map<String, List<Map<String, Object>>> tables = new LinkedHashMap<>();
            List<Path> files;
            if (folder) {
                try (var list = Files.list(path)) {
                    files = list.filter(p -> p.getFileName().toString().endsWith(".json"))
                            .filter(p -> !p.getFileName().toString().startsWith("_"))
                            .sorted().toList();
                }
            } else {
                files = List.of(path);
            }
            for (Path f : files) {
                String target = !folder && table != null && !table.isBlank()
                        ? table : f.getFileName().toString().replaceFirst("\\.json$", "");
                if (!isSafeIdentifier(target)) {
                    return "Invalid target table name: " + target;
                }
                tables.put(target, objectMapper.readValue(f.toFile(),
                        objectMapper.getTypeFactory().constructCollectionType(List.class, Map.class)));
            }
            Map<String, List<String>> checkBy = checkExisting ? uniqueColumnsFor(path, folder, tables.keySet()) : null;
            Map<String, Integer> inserted = new SeedLoader(dataSource, objectMapper).importTables(tables, checkBy, folder);

            StringBuilder out = new StringBuilder();
            int total = 0;
            for (var e : inserted.entrySet()) {
                int offered = tables.get(e.getKey()).size();
                total += e.getValue();
                out.append("Imported ").append(e.getValue()).append(" row(s) into '").append(e.getKey()).append("'");
                if (checkExisting && offered > e.getValue()) {
                    out.append(", ").append(offered - e.getValue()).append(" already there");
                }
                out.append(".\n");
            }
            if (folder) {
                out.append("Total: ").append(total).append(" row(s) from ").append(inserted.size()).append(" file(s).\n");
            }
            if (domain != null) {
                int n = new org.springframework.jdbc.core.JdbcTemplate(dataSource).update("UPDATE sites SET domain = ?", domain);
                out.append("Set the domain of ").append(n).append(" site(s) to '").append(domain).append("'.\n");
            }
            return out.toString().strip();
        } catch (Exception e) {
            return "Import failed: " + e.getMessage()
                    + (checkExisting ? "" : " (rows with existing primary keys will conflict: use --check-existing, clear the table or export a subset).");
        }
    }

    /** Columns to match on per table: the export's _unique_columns.json, else PHP's defaults, else id. */
    private Map<String, List<String>> uniqueColumnsFor(Path path, boolean folder, java.util.Set<String> tables) throws Exception {
        Path dir = folder ? path : path.toAbsolutePath().getParent();
        Map<String, List<String>> fromExport = Map.of();
        Path sidecar = dir == null ? null : dir.resolve(UNIQUE_COLUMNS_FILE);
        if (sidecar != null && Files.isRegularFile(sidecar)) {
            fromExport = objectMapper.readValue(sidecar.toFile(), objectMapper.getTypeFactory()
                    .constructMapType(Map.class, objectMapper.getTypeFactory().constructType(String.class),
                            objectMapper.getTypeFactory().constructCollectionType(List.class, String.class)));
        }
        Map<String, List<String>> by = new LinkedHashMap<>();
        for (String t : tables) {
            by.put(t, fromExport.getOrDefault(t, DEFAULT_UNIQUE_COLUMNS.getOrDefault(t, List.of("id"))));
        }
        return by;
    }

    /** The host of a URL such as https://www.example.com/path, or null. */
    static String hostOf(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        try {
            String u = url.contains("://") ? url.trim() : "http://" + url.trim();
            String host = java.net.URI.create(u).getHost();
            return host == null || host.isBlank() ? null : host;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static List<String> csv(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return java.util.Arrays.stream(value.split(",")).map(String::trim).filter(v -> !v.isEmpty()).toList();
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
        List<String> isoCodes = org.hashtagcms.core.install.LanguageInstaller.parse(requested);
        if (isoCodes.isEmpty()) {
            return "Please provide at least one language ISO code, e.g. ./htcms cms:language-install fr,de";
        }
        try {
            return new org.hashtagcms.core.install.LanguageInstaller(new org.springframework.jdbc.core.JdbcTemplate(dataSource))
                    .install(isoCodes, siteId);
        } catch (Exception e) {
            return "Failed: " + e.getMessage();
        }
    }

    private static boolean isSafeIdentifier(String s) {
        return s != null && s.matches("[A-Za-z0-9_]+");
    }
}
