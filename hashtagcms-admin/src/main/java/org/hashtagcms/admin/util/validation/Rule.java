package org.hashtagcms.admin.util.validation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Rule objects for {@link org.hashtagcms.admin.util.HashtagCmsValidator}, as Laravel's {@code Illuminate\Validation\Rule}.
 * Put one in a field's rule list next to string rules:
 *
 * <pre>
 * Map.of("alias", List.of("required", "max:64",
 *         Rule.unique("themes").where("site_id", siteId).whereNull("deleted_at").ignore(id)))
 * </pre>
 *
 * is PHP's {@code ['required', 'max:64', Rule::unique('themes')->where('site_id', $siteId)->whereNull('deleted_at')->ignore($id)]}.
 */
public final class Rule {

    private Rule() {
    }

    /** {@code Rule::unique($table)}: the column is the field's own name. */
    public static Unique unique(String table) {
        return new Unique(table, null);
    }

    /** {@code Rule::unique($table, $column)}. */
    public static Unique unique(String table, String column) {
        return new Unique(table, column);
    }

    /** No other row of {@code table} may have the value. Built with the fluent methods, then read by UniqueRule. */
    public static final class Unique {

        /** One extra condition: {@code column = value}, {@code IS NULL}, {@code IS NOT NULL} or {@code COALESCE(column, '') = value}. */
        public record Condition(String column, String kind, Object value) {
        }

        private final String table;
        private final String column;
        private final List<Condition> conditions = new ArrayList<>();
        private Object ignoreId;
        private String idColumn = "id";

        private Unique(String table, String column) {
            this.table = table;
            this.column = column;
        }

        /** {@code ->where($column, $value)}. */
        public Unique where(String column, Object value) {
            conditions.add(new Condition(column, "=", value));
            return this;
        }

        /** {@code ->whereNull($column)}, e.g. {@code whereNull("deleted_at")} to look at live rows only. */
        public Unique whereNull(String column) {
            conditions.add(new Condition(column, "null", null));
            return this;
        }

        /** {@code ->whereNotNull($column)}. */
        public Unique whereNotNull(String column) {
            conditions.add(new Condition(column, "notnull", null));
            return this;
        }

        /** {@code column = value} where an empty value also matches NULL (a property saved with no group). */
        public Unique whereOrEmpty(String column, String value) {
            conditions.add(new Condition(column, "orempty", value == null ? "" : value));
            return this;
        }

        /** {@code ->ignore($id)}: leaves out the record being edited. Null or 0 (a new record) ignores nothing. */
        public Unique ignore(Object id) {
            this.ignoreId = id;
            return this;
        }

        /** {@code ->ignore($id, $idColumn)}. */
        public Unique ignore(Object id, String idColumn) {
            this.ignoreId = id;
            this.idColumn = idColumn;
            return this;
        }

        public String table() {
            return table;
        }

        /** The column to check, or null for the field's own name. */
        public String column() {
            return column;
        }

        public List<Condition> conditions() {
            return Collections.unmodifiableList(conditions);
        }

        public Object ignoreId() {
            return ignoreId;
        }

        public String idColumn() {
            return idColumn;
        }
    }
}
