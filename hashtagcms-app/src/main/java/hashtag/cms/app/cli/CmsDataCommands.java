package hashtag.cms.app.cli;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.shell.standard.ShellComponent;
import org.springframework.shell.standard.ShellMethod;
import org.springframework.shell.standard.ShellOption;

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
 * (schema-agnostic). {@code cms:register-modules-from-view-folder} and
 * {@code cms:language-install} replicate multi-table PHP logic and are registered
 * with guidance pending a dedicated implementation.
 */
@ShellComponent
public class CmsDataCommands {

    private final DataSource dataSource;
    private final ObjectMapper objectMapper;

    public CmsDataCommands(DataSource dataSource, ObjectMapper objectMapper) {
        this.dataSource = dataSource;
        this.objectMapper = objectMapper;
    }

    @ShellMethod(key = "cms:validation", value = "[#CMS]: Output the columns of a table (to build validators)")
    public String validation(@ShellOption(help = "Table name, e.g. users") String table) {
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

    @ShellMethod(key = "cms:exportdata", value = "[#CMS]: Export a table's rows to a JSON file ('all' = every table)")
    public String exportData(
            @ShellOption(help = "Table name, or 'all' for every base table") String table,
            @ShellOption(help = "Output directory", defaultValue = "export") String output) {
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
             PreparedStatement ps = c.prepareStatement(
                     "SELECT table_name FROM information_schema.tables "
                             + "WHERE table_schema = DATABASE() AND table_type = 'BASE TABLE' "
                             + "AND table_name <> 'flyway_schema_history' ORDER BY table_name");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                tables.add(rs.getString(1));
            }
        }
        return tables;
    }

    @ShellMethod(key = "cms:importdata", value = "[#CMS]: Import rows from a JSON file into a table")
    public String importData(
            @ShellOption(help = "Path to the JSON file produced by cms:exportdata") String file,
            @ShellOption(help = "Target table (defaults to the file's base name)", defaultValue = ShellOption.NULL) String table) {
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
            List<String> cols = new ArrayList<>(rows.get(0).keySet());
            String sql = "INSERT INTO " + target + " (" + String.join(",", cols) + ") VALUES ("
                    + String.join(",", cols.stream().map(x -> "?").toList()) + ")";
            int inserted = 0;
            try (Connection c = dataSource.getConnection();
                 PreparedStatement ps = c.prepareStatement(sql)) {
                for (Map<String, Object> row : rows) {
                    for (int i = 0; i < cols.size(); i++) {
                        ps.setObject(i + 1, row.get(cols.get(i)));
                    }
                    ps.addBatch();
                }
                for (int r : ps.executeBatch()) {
                    if (r >= 0 || r == PreparedStatement.SUCCESS_NO_INFO) {
                        inserted++;
                    }
                }
            }
            return "Imported " + inserted + " row(s) into '" + target + "'.";
        } catch (Exception e) {
            return "Import failed: " + e.getMessage()
                    + " (rows with existing primary keys will conflict — clear the table or export a subset).";
        }
    }

    private static final java.util.Set<String> SKIP_FOLDERS =
            java.util.Set.of("auth", "_layout_", "_services_", "example", "fragments");

    @ShellMethod(key = "cms:register-modules-from-view-folder",
            value = "[#CMS]: Scan a theme view folder and register each template as a Frontend Module")
    public String registerModules(
            @ShellOption(value = "--path", help = "Directory of frontend templates to scan",
                    defaultValue = "hashtagcms-frontend/src/main/resources/templates/views/fe/modern") String path,
            @ShellOption(value = "--site-id", help = "Site id to register modules for", defaultValue = "1") long siteId) {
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

    // iso -> {name, language_code, is_rtl}
    private static final Map<String, String[]> KNOWN_LANGS = Map.ofEntries(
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

    @ShellMethod(key = "cms:language-install", value = "[#CMS]: Install additional languages (langs + per-site link)")
    public String languageInstall(
            @ShellOption(help = "Comma-separated ISO codes, e.g. fr,de,ar", defaultValue = ShellOption.NULL) String langs,
            @ShellOption(value = "--site-id", help = "Site id to link the languages to", defaultValue = "1") long siteId) {
        if (langs == null || langs.isBlank()) {
            return "Please provide at least one language ISO code, e.g. ./htcms cms:language-install fr,de";
        }
        int installed = 0, linked = 0, existing = 0;
        StringBuilder out = new StringBuilder();
        try (Connection c = dataSource.getConnection()) {
            for (String raw : langs.split(",")) {
                String iso = raw.trim().toLowerCase(java.util.Locale.ROOT);
                if (iso.isEmpty()) {
                    continue;
                }
                String[] meta = KNOWN_LANGS.getOrDefault(iso,
                        new String[]{iso.toUpperCase(java.util.Locale.ROOT), iso, "0"});
                long langId = findLangId(c, iso);
                if (langId == 0) {
                    try (PreparedStatement ps = c.prepareStatement(
                            "INSERT INTO langs (name, iso_code, language_code, date_format_lite, date_format_full, "
                                    + "is_rtl, created_at, updated_at) VALUES (?,?,?, 'Y-m-d','y-m-d H:i:s', ?, NOW(), NOW())",
                            PreparedStatement.RETURN_GENERATED_KEYS)) {
                        ps.setString(1, meta[0]);
                        ps.setString(2, iso);
                        ps.setString(3, meta[1]);
                        ps.setInt(4, Integer.parseInt(meta[2]));
                        ps.executeUpdate();
                        try (ResultSet keys = ps.getGeneratedKeys()) {
                            langId = keys.next() ? keys.getLong(1) : 0;
                        }
                    }
                    installed++;
                    out.append("  installed ").append(meta[0]).append(" (").append(iso).append(")\n");
                } else {
                    existing++;
                }
                // link to site
                if (langId > 0 && !langSiteExists(c, siteId, langId)) {
                    try (PreparedStatement ps = c.prepareStatement(
                            "INSERT INTO lang_site (site_id, lang_id, position, created_at, updated_at) "
                                    + "VALUES (?,?, (SELECT COALESCE(MAX(position),0)+1 FROM lang_site ls WHERE ls.site_id = ?), NOW(), NOW())")) {
                        ps.setLong(1, siteId);
                        ps.setLong(2, langId);
                        ps.setLong(3, siteId);
                        ps.executeUpdate();
                    }
                    linked++;
                }
            }
        } catch (Exception e) {
            return out + "Failed: " + e.getMessage();
        }
        return out + "Languages: " + installed + " installed, " + existing + " already present; "
                + linked + " linked to site " + siteId + ".";
    }

    private long findLangId(Connection c, String iso) throws Exception {
        try (PreparedStatement ps = c.prepareStatement("SELECT id FROM langs WHERE iso_code = ? LIMIT 1")) {
            ps.setString(1, iso);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        }
    }

    private boolean langSiteExists(Connection c, long siteId, long langId) throws Exception {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT COUNT(*) FROM lang_site WHERE site_id = ? AND lang_id = ?")) {
            ps.setLong(1, siteId);
            ps.setLong(2, langId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getLong(1) > 0;
            }
        }
    }

    private static boolean isSafeIdentifier(String s) {
        return s != null && s.matches("[A-Za-z0-9_]+");
    }
}
