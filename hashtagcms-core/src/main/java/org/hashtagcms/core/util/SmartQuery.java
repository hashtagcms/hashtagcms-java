package org.hashtagcms.core.util;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.hashtagcms.core.db.SqlDialect;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * A query module's query written as JSON instead of SQL (PHP {@code SmartQuery}), used when
 * {@code htcms.admin.json-query-in-query-module} is on:
 * <pre>{"from": "pages", "select": "id, name", "where": [["site_id", ":site_id"], ["read_count", "&gt;", 10]],
 *  "orderBy": ["id", "desc"], "limit": 5, "offset": 0}</pre>
 * A value starting with {@code :} is taken from the replacements (such as {@code :site_id}). Table and column names
 * must be plain identifiers and operators come from a fixed list; values are always bound, never put in the SQL.
 */
public final class SmartQuery {

    /** The SQL and its named parameters. */
    public record Sql(String sql, Map<String, Object> params) {
    }

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)?");
    private static final Pattern ALIASED = Pattern.compile("(?i)(.+?)\\s+as\\s+([A-Za-z_][A-Za-z0-9_]*)");
    private static final Set<String> OPERATORS = Set.of("=", "!=", "<>", "<", ">", "<=", ">=", "like", "not like");

    private SmartQuery() {
    }

    /**
     * The SQL for {@code query}, or null when it is not a JSON object with {@code from} (then it is ordinary SQL).
     *
     * @throws IllegalArgumentException for a JSON query with a name or operator that is not allowed
     */
    public static Sql toSql(String query, Map<String, ?> replacements, SqlDialect dialect) {
        if (query == null || !query.trim().startsWith("{")) {
            return null;
        }
        JsonNode config;
        try {
            config = JSON.readTree(query);
        } catch (Exception e) {
            return null;
        }
        if (config == null || !config.isObject() || !config.hasNonNull("from")) {
            return null;
        }
        SqlDialect d = dialect != null ? dialect : SqlDialect.current();
        Map<String, Object> params = new LinkedHashMap<>();
        StringBuilder sql = new StringBuilder("SELECT ");

        List<String> columns = new ArrayList<>();
        JsonNode select = config.get("select");
        if (select != null && select.isArray()) {
            select.forEach(c -> columns.add(c.asText().trim()));
        } else if (select != null && !select.isNull()) {
            for (String c : select.asText().split(",")) {
                columns.add(c.trim());
            }
        }
        columns.removeIf(String::isEmpty);
        if (columns.isEmpty()) {
            sql.append('*');
        } else {
            List<String> rendered = new ArrayList<>();
            for (String c : columns) {
                rendered.add(column(c, d));
            }
            sql.append(String.join(", ", rendered));
        }
        sql.append(" FROM ").append(identifier(config.get("from").asText(), d));

        JsonNode where = config.get("where");
        if (where != null && where.isArray()) {
            List<String> conditions = new ArrayList<>();
            for (JsonNode condition : where) {
                if (!condition.isArray() || (condition.size() != 2 && condition.size() != 3)) {
                    continue; // PHP skips anything else
                }
                String col = identifier(condition.get(0).asText(), d);
                String op = condition.size() == 3 ? condition.get(1).asText().trim().toLowerCase(Locale.ROOT) : "=";
                if (!OPERATORS.contains(op)) {
                    throw new IllegalArgumentException("Operator not allowed in a JSON query: " + op);
                }
                Object value = value(condition.get(condition.size() - 1), replacements);
                if (value == null) {
                    conditions.add(col + ("=".equals(op) ? " IS NULL" : " IS NOT NULL"));
                    continue;
                }
                String name = "sq" + params.size();
                params.put(name, value);
                conditions.add(col + " " + op.toUpperCase(Locale.ROOT) + " :" + name);
            }
            if (!conditions.isEmpty()) {
                sql.append(" WHERE ").append(String.join(" AND ", conditions));
            }
        }

        JsonNode orderBy = config.get("orderBy");
        if (orderBy != null && orderBy.isArray()) {
            String col = orderBy.size() > 0 ? orderBy.get(0).asText() : "id";
            String dir = orderBy.size() > 1 ? orderBy.get(1).asText().trim().toLowerCase(Locale.ROOT) : "asc";
            if (!"asc".equals(dir) && !"desc".equals(dir)) {
                throw new IllegalArgumentException("Order direction must be asc or desc: " + dir);
            }
            sql.append(" ORDER BY ").append(identifier(col, d)).append(' ').append(dir.toUpperCase(Locale.ROOT));
        }
        if (config.hasNonNull("limit")) {
            sql.append(" LIMIT ").append(Math.max(0, config.get("limit").asInt()));
        }
        if (config.hasNonNull("offset")) {
            if (!config.hasNonNull("limit") && d.isMySqlFamily()) {
                sql.append(" LIMIT 18446744073709551615"); // MySQL needs a LIMIT before OFFSET
            }
            sql.append(" OFFSET ").append(Math.max(0, config.get("offset").asInt()));
        }
        return new Sql(sql.toString(), params);
    }

    private static Object value(JsonNode node, Map<String, ?> replacements) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isTextual()) {
            String text = node.asText();
            if (text.startsWith(":") && replacements != null && replacements.containsKey(text.substring(1))) {
                return replacements.get(text.substring(1));
            }
            return text;
        }
        if (node.isIntegralNumber()) {
            return node.asLong();
        }
        if (node.isNumber()) {
            return node.asDouble();
        }
        if (node.isBoolean()) {
            return node.asBoolean() ? 1 : 0;
        }
        return node.toString();
    }

    private static String column(String c, SqlDialect d) {
        if ("*".equals(c)) {
            return c;
        }
        var aliased = ALIASED.matcher(c);
        if (aliased.matches()) {
            return identifier(aliased.group(1).trim(), d) + " AS " + d.quote(aliased.group(2));
        }
        return identifier(c, d);
    }

    private static String identifier(String name, SqlDialect d) {
        String n = name == null ? "" : name.trim();
        if (n.endsWith(".*") && IDENTIFIER.matcher(n.substring(0, n.length() - 2)).matches()) {
            return d.quote(n.substring(0, n.length() - 2)) + ".*";
        }
        if (!IDENTIFIER.matcher(n).matches()) {
            throw new IllegalArgumentException("Not a table or column name: " + name);
        }
        String[] parts = n.split("\\.");
        return parts.length == 2 ? d.quote(parts[0]) + "." + d.quote(parts[1]) : d.quote(n);
    }
}
