package org.hashtagcms.admin.baseoperations;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Builds the admin CSV download (PHP {@code Downloader::download} with Laracsv): the record's own
 * columns first, then each relation's columns as {@code relation.column}, then
 * {@code created_at} and {@code updated_at}; {@code deleted_at} is left out, and so is a
 * relation's {@code id}. A relation that holds several rows contributes its first one.
 *
 * <p>Values that a spreadsheet would run as a formula ({@code = + - @} at the start) are
 * prefixed with {@code '}, so a record can't plant a formula in the file someone opens.</p>
 */
public final class CsvExport {

    private static final Set<String> TIMESTAMPS = Set.of("created_at", "updated_at", "deleted_at");

    private CsvExport() {
    }

    public static String toCsv(List<Map<String, Object>> rows, Collection<String> relations) {
        return toCsv(rows, relations, List.of());
    }

    /**
     * Columns in {@code columnOrder} (the entity's field order, which follows the table) come first, in that order;
     * other columns follow alphabetically. The rows are hash maps, so without this the columns came out in a
     * different order on every download (QA 2026-12-07, J12).
     */
    public static String toCsv(List<Map<String, Object>> rows, Collection<String> relations, List<String> columnOrder) {
        Set<String> rel = relations == null ? Set.of() : new LinkedHashSet<>(relations);
        Set<String> own = new LinkedHashSet<>();
        Set<String> nested = new LinkedHashSet<>();
        boolean created = false;
        boolean updated = false;
        for (Map<String, Object> row : rows) {
            for (var e : row.entrySet()) {
                String key = e.getKey();
                if ("created_at".equals(key)) { created = true; continue; }
                if ("updated_at".equals(key)) { updated = true; continue; }
                if (TIMESTAMPS.contains(key)) continue;
                Map<?, ?> child = asMap(e.getValue());
                if (rel.contains(key) || child != null) {
                    if (child != null) {
                        for (Object ck : child.keySet()) {
                            String c = String.valueOf(ck);
                            if (!"id".equals(c) && !TIMESTAMPS.contains(c)) nested.add(key + "." + c);
                        }
                    }
                    continue;
                }
                own.add(key);
            }
        }
        List<String> order = columnOrder == null ? List.of() : columnOrder;
        List<String> columns = new ArrayList<>(own);
        columns.sort((a, b) -> {
            if (a.equals(b)) return 0;
            if ("id".equals(a)) return -1;
            if ("id".equals(b)) return 1;
            int ia = order.indexOf(a), ib = order.indexOf(b);
            if (ia >= 0 && ib >= 0) return Integer.compare(ia, ib);
            if (ia >= 0) return -1;
            if (ib >= 0) return 1;
            return a.compareTo(b);
        });
        List<String> nestedSorted = new ArrayList<>(nested);
        java.util.Collections.sort(nestedSorted);
        columns.addAll(nestedSorted);
        if (created) columns.add("created_at");
        if (updated) columns.add("updated_at");

        StringBuilder sb = new StringBuilder();
        appendLine(sb, columns);
        for (Map<String, Object> row : rows) {
            List<String> values = new ArrayList<>(columns.size());
            for (String col : columns) {
                values.add(format(valueOf(row, col)));
            }
            appendLine(sb, values);
        }
        return sb.toString();
    }

    private static Object valueOf(Map<String, Object> row, String column) {
        int dot = column.indexOf('.');
        if (dot > 0 && !row.containsKey(column)) {
            Map<?, ?> child = asMap(row.get(column.substring(0, dot)));
            return child == null ? null : child.get(column.substring(dot + 1));
        }
        return row.get(column);
    }

    /** A related record as a map: the map itself, or the first map of a list. */
    private static Map<?, ?> asMap(Object value) {
        if (value instanceof Map<?, ?> m) return m;
        if (value instanceof List<?> list && !list.isEmpty() && list.get(0) instanceof Map<?, ?> first) return first;
        return null;
    }

    private static String format(Object value) {
        if (value == null) return "";
        String s = String.valueOf(value);
        if (!s.isEmpty() && "=+-@".indexOf(s.charAt(0)) >= 0 && !(value instanceof Number)) {
            s = "'" + s;
        }
        return s;
    }

    private static void appendLine(StringBuilder sb, List<String> cells) {
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) sb.append(',');
            String c = cells.get(i);
            if (c.contains(",") || c.contains("\"") || c.contains("\n") || c.contains("\r")) {
                sb.append('"').append(c.replace("\"", "\"\"")).append('"');
            } else {
                sb.append(c);
            }
        }
        sb.append("\r\n");
    }
}
