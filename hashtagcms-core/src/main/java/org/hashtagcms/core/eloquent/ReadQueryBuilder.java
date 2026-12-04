package org.hashtagcms.core.eloquent;

import org.hashtagcms.core.repo.GenericQueryRepository;

import java.util.*;
import java.util.regex.Pattern;

/**
 * Laravel-style read query builder for an {@link EloquentWrapper}.
 *
 * <p>Every value is sent as a bound parameter ({@code :p0}, {@code :p1} ...), never pasted
 * into the SQL text, and every column, alias and relation name must be a plain identifier.
 * That makes it safe to pass user input (for example the admin search box) as a value.</p>
 *
 * <p>Global scopes (soft delete, site, language) are applied when the SQL is built, so they
 * can be switched off per query with {@link #withoutGlobalScope(String)} or
 * {@link #withoutGlobalScopes()}, like Laravel. Scope conditions are always ANDed with the
 * query's own conditions, even when the query uses {@link #orWhere}.</p>
 */
public class ReadQueryBuilder<T> {

    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");
    /** {@code col}, {@code rel.col}, {@code rel.*} or either with {@code AS alias}. */
    private static final Pattern SELECT_FIELD = Pattern.compile(
            "(?i)([A-Za-z_][A-Za-z0-9_]*\\.)?([A-Za-z_][A-Za-z0-9_]*|\\*)(\\s+as\\s+[A-Za-z_][A-Za-z0-9_]*)?");

    private static final Set<String> SQL_RESERVED = Set.of(
            "GROUP", "ORDER", "LEFT", "RIGHT", "SELECT", "WHERE", "FROM", "BY", "INDEX", "KEY", "TABLE", "CHECK", "DEFAULT",
            "LOOP", "USER", "LIMIT", "OFFSET"
    );

    private final EloquentWrapper<T> wrapper;
    private final GenericQueryRepository genericQueryRepository;
    private final boolean scopesEnabled;

    private final List<String> with = new ArrayList<>();
    private final List<String> fields = new ArrayList<>();
    private final List<Condition> andWhereList = new ArrayList<>();
    private final List<Condition> orWhereList = new ArrayList<>();
    private final List<String> orderBy = new ArrayList<>();
    private final Set<String> removedScopes = new HashSet<>();
    private boolean allScopesRemoved = false;
    private Long limit = null;
    private Long offset = null;

    // Constructor -----------------------------------------------------------------------------
    ReadQueryBuilder(EloquentWrapper<T> wrapper, GenericQueryRepository em) {
        this(wrapper, em, true);
    }

    private ReadQueryBuilder(EloquentWrapper<T> wrapper, GenericQueryRepository em, boolean scopesEnabled) {
        this.genericQueryRepository = em;
        this.wrapper = wrapper;
        this.scopesEnabled = scopesEnabled;
    }

    // Relations and columns -------------------------------------------------------------------
    public ReadQueryBuilder<T> with(List<String> with) {
        if (with != null) {
            this.with.addAll(with);
        }
        return this;
    }

    public ReadQueryBuilder<T> select(List<String> fields) {
        if (fields != null) {
            this.fields.addAll(fields);
        }
        return this;
    }

    // Global scopes -----------------------------------------------------------------------------
    /** Skips one named global scope (e.g. {@code "site"}, {@code "softDelete"}) for this query. */
    public ReadQueryBuilder<T> withoutGlobalScope(String name) {
        this.removedScopes.add(name);
        return this;
    }

    /** Skips every global scope of the wrapper for this query (Laravel {@code withoutGlobalScopes()}). */
    public ReadQueryBuilder<T> withoutGlobalScopes() {
        this.allScopesRemoved = true;
        return this;
    }

    // Conditions -----------------------------------------------------------------------------
    public ReadQueryBuilder<T> where(String column, Operator operator, Object value) {
        this.andWhereList.add(new Where(new WhereClause(column, operator, value)));
        return this;
    }

    public ReadQueryBuilder<T> orWhere(String column, Operator operator, Object value) {
        this.orWhereList.add(new Where(new WhereClause(column, operator, value)));
        return this;
    }

    public ReadQueryBuilder<T> whereIn(String column, Object value) {
        return where(column, Operator.IN, value);
    }

    public ReadQueryBuilder<T> whereBetween(String column, Object value) {
        return where(column, Operator.BETWEEN, value);
    }

    public ReadQueryBuilder<T> whereNull(String column) {
        return where(column, Operator.IS_NULL, null);
    }

    public ReadQueryBuilder<T> whereNotNull(String column) {
        return where(column, Operator.IS_NOT_NULL, null);
    }

    /**
     * Matches the row with this primary key (Laravel {@code whereKey}). For a composite key
     * pass the {@code @Embeddable} id object or a map of key column to value.
     */
    public ReadQueryBuilder<T> whereKey(Object id) {
        List<String> keys = wrapper.getPrimaryKeys();
        if (keys.size() == 1) {
            return where(keys.getFirst(), Operator.EQUALS, id);
        }
        Map<String, Object> values = WrapperUtility.compositeKeyValues(id);
        for (String key : keys) {
            if (!values.containsKey(key)) {
                throw new IllegalArgumentException("Missing value for key column '" + key + "' of " + wrapper.table);
            }
            where(key, Operator.EQUALS, values.get(key));
        }
        return this;
    }

    /** Keeps rows that have at least one related row (Laravel {@code has}). */
    public ReadQueryBuilder<T> has(String relation) {
        this.andWhereList.add(new Has(relation, true));
        return this;
    }

    /** Keeps rows that have no related row (Laravel {@code doesntHave}). */
    public ReadQueryBuilder<T> doesntHave(String relation) {
        this.andWhereList.add(new Has(relation, false));
        return this;
    }

    /** Keeps rows with a related row matching the condition (Laravel {@code whereHas}). */
    public ReadQueryBuilder<T> whereHas(String relation, String column, Operator operator, Object value) {
        return where(relation + "." + column, operator, value);
    }

    // Pagination and order ------------------------------------------------------------------------
    public ReadQueryBuilder<T> limit(long limit) {
        this.limit = limit;
        return this;
    }

    public ReadQueryBuilder<T> offset(long offset) {
        this.offset = offset;
        return this;
    }

    public ReadQueryBuilder<T> orderBy(String column) {
        this.orderBy.add(column(column) + " ASC");
        return this;
    }

    public ReadQueryBuilder<T> orderByDesc(String column) {
        this.orderBy.add(column(column) + " DESC");
        return this;
    }

    // Aggregates -----------------------------------------------------------------------------
    /** Number of matching rows (Laravel {@code count()}). */
    public long count() {
        relationExistCheck();
        Params params = new Params();
        String query = "SELECT COUNT(*) FROM " + wrapper.table + whereQuery(params);
        return genericQueryRepository.runCountQuery(query, params.values);
    }

    /** Same as {@link #count()}; kept for existing callers. */
    public long totalCount() {
        return count();
    }

    /** True when at least one row matches (Laravel {@code exists()}). */
    public boolean exists() {
        relationExistCheck();
        Params params = new Params();
        String query = "SELECT 1 FROM " + wrapper.table + whereQuery(params) + " LIMIT 1";
        List<Map<String, Object>> rows = genericQueryRepository.runQuery(query, params.values);
        return rows != null && !rows.isEmpty();
    }

    /** True when no row matches (Laravel {@code doesntExist()}). */
    public boolean doesntExist() {
        return !exists();
    }

    /** Largest value of the column, or null when nothing matches. */
    public Object max(String column) {
        return aggregate("MAX", column);
    }

    /** Smallest value of the column, or null when nothing matches. */
    public Object min(String column) {
        return aggregate("MIN", column);
    }

    /** Sum of the column; 0 when nothing matches, like Laravel. */
    public Number sum(String column) {
        Object value = aggregate("SUM", column);
        return value instanceof Number n ? n : 0;
    }

    /** Average of the column, or null when nothing matches. */
    public Number avg(String column) {
        Object value = aggregate("AVG", column);
        return value instanceof Number n ? n : null;
    }

    private Object aggregate(String function, String column) {
        relationExistCheck();
        Params params = new Params();
        String query = "SELECT " + function + "(" + column(column) + ") AS aggregate FROM " + wrapper.table
                + whereQuery(params);
        List<Map<String, Object>> rows = genericQueryRepository.runQuery(query, params.values);
        if (rows == null || rows.isEmpty() || rows.getFirst() == null) {
            return null;
        }
        Map<String, Object> row = rows.getFirst();
        for (Map.Entry<String, Object> e : row.entrySet()) {
            if ("aggregate".equalsIgnoreCase(e.getKey())) {
                return e.getValue();
            }
        }
        return row.isEmpty() ? null : row.values().iterator().next();
    }

    // Fetch -----------------------------------------------------------------------------------
    public List<Map<String, Object>> get() {
        relationExistCheck();

        Map<String, List<String>> dividedFields = bifurcateFields();
        List<Map<String, Object>> data = loadCurrent(dividedFields.get(wrapper.table));

        for (String relation : with) {
            PatchingUtility.patch(relation, dividedFields.get(relation), wrapper.relations.get(relation), data);
        }
        stripHidden(data);
        return data;
    }

    /** Drops the wrapper's hidden columns (password hashes, tokens) from fetched rows. */
    private void stripHidden(List<Map<String, Object>> rows) {
        if (wrapper.hidden.isEmpty() || rows == null) {
            return;
        }
        for (Map<String, Object> row : rows) {
            if (row != null) {
                row.keySet().removeIf(wrapper::isHidden);
            }
        }
    }

    private List<Map<String, Object>> loadCurrent(final List<String> fields) {
        Params params = new Params();
        String query = selectQuery(fields) + whereQuery(params) + orderByQuery() + paginationQuery();
        return genericQueryRepository.runQuery(query, params.values);
    }

    // SQL building -------------------------------------------------------------------------------
    public static String escapeField(String field) {
        if (field == null) return "";
        String trimmed = field.trim();
        if (SQL_RESERVED.contains(trimmed.toUpperCase())) {
            return org.hashtagcms.core.db.SqlDialect.current().quote(trimmed);
        }
        return trimmed;
    }

    /** Validates a plain identifier (column, table or alias) and escapes reserved words. */
    static String identifier(String name) {
        if (name == null || !IDENTIFIER.matcher(name.trim()).matches()) {
            throw new IllegalArgumentException("Invalid identifier: " + name);
        }
        return escapeField(name);
    }

    /** A column of this table, optionally qualified with the table name itself. */
    private String column(String name) {
        if (name != null && name.contains(".")) {
            String[] parts = name.split("\\.", 2);
            if (parts[0].trim().equals(wrapper.table)) {
                return identifier(parts[0]) + "." + identifier(parts[1]);
            }
        }
        return identifier(name);
    }

    private String selectField(String field) {
        String trimmed = field.trim();
        if (!SELECT_FIELD.matcher(trimmed).matches()) {
            throw new IllegalArgumentException("Invalid select field: " + field);
        }
        String[] parts = trimmed.split("(?i)\\s+as\\s+");
        String base = "*".equals(parts[0]) ? "*" : escapeField(parts[0]);
        return parts.length > 1 ? base + " AS " + parts[1].trim() : base;
    }

    private String selectQuery(final List<String> fields) {
        StringBuilder sb = new StringBuilder("SELECT ");
        if (fields == null || fields.isEmpty() || (fields.size() == 1 && "*".equals(fields.getFirst()))) {
            sb.append("*");
        } else {
            sb.append(String.join(",", fields.stream().map(this::selectField).toList()));
        }
        return sb.append(" FROM ").append(wrapper.table).toString();
    }

    private String whereQuery(Params params) {
        List<String> parts = new ArrayList<>();
        for (Condition scope : scopeConditions()) {
            parts.add(scope.toSql(this, params));
        }

        List<String> ands = new ArrayList<>();
        for (Condition c : andWhereList) {
            ands.add(c.toSql(this, params));
        }
        String user = String.join(" AND ", ands);
        if (!orWhereList.isEmpty()) {
            List<String> ors = new ArrayList<>();
            for (Condition c : orWhereList) {
                ors.add(c.toSql(this, params));
            }
            user = (user.isEmpty() ? "" : "(" + user + ") OR ") + "(" + String.join(" OR ", ors) + ")";
            user = "(" + user + ")";
        }
        if (!user.isEmpty()) {
            parts.add(user);
        }
        return parts.isEmpty() ? "" : " WHERE " + String.join(" AND ", parts);
    }

    /** Conditions the wrapper's active global scopes add, collected on a scope-less builder. */
    private List<Condition> scopeConditions() {
        if (!scopesEnabled || allScopesRemoved || wrapper.globalScopes.isEmpty()) {
            return List.of();
        }
        ReadQueryBuilder<T> collector = new ReadQueryBuilder<>(wrapper, genericQueryRepository, false);
        wrapper.globalScopes.forEach((name, scope) -> {
            if (!removedScopes.contains(name)) {
                scope.apply(collector);
            }
        });
        return collector.andWhereList;
    }

    private String formatWhere(WhereClause clause, Params params) {
        String column = clause.column();
        if (column.contains(".")) {
            String[] parts = column.split("\\.", 2);
            String relation = parts[0].trim();
            if (this.wrapper.relations.containsKey(relation)) {
                return formatRelationClause(relation, parts[1].trim(), clause, params);
            }
            if (!relation.equals(wrapper.table)) {
                throw new IllegalArgumentException("Relation '" + relation + "' is not defined on " + wrapper.table);
            }
        }
        return formatCondition(column(column), clause.operator(), clause.value(), params);
    }

    static String formatCondition(String column, Operator operator, Object value, Params params) {
        switch (operator) {
            case IS_NULL, IS_NOT_NULL -> {
                return column + " " + operator.getSql();
            }
            case IN -> {
                if (!(value instanceof Collection<?> values)) {
                    throw new IllegalArgumentException("IN operator requires a collection of values (List or Set).");
                }
                List<String> binds = new ArrayList<>();
                for (Object v : values) {
                    if (v != null) {
                        binds.add(params.bind(v));
                    }
                }
                return binds.isEmpty() ? "1=0" : column + " IN (" + String.join(", ", binds) + ")";
            }
            case BETWEEN -> {
                if (!(value instanceof Collection<?> values) || values.size() != 2) {
                    throw new IllegalArgumentException("BETWEEN operator requires exactly two values");
                }
                Iterator<?> it = values.iterator();
                return column + " BETWEEN " + params.bind(it.next()) + " AND " + params.bind(it.next());
            }
            default -> {
                if (value == null) {
                    return column + (operator == Operator.NOT_EQUALS ? " IS NOT NULL" : " IS NULL");
                }
                return column + " " + operator.getSql() + " " + params.bind(value);
            }
        }
    }

    private String formatRelationClause(String relation, String relatedField, WhereClause clause, Params params) {
        RelationConfig<?> config = this.wrapper.relations.get(relation);
        Relation type = config.type;
        String relatedTable = config.relatedClass.table;
        String field = identifier(relatedField);

        if (type == Relation.BELONGS_TO || type == Relation.HAS_ONE || type == Relation.HAS_MANY) {
            List<String> inner = new ArrayList<>();
            inner.add(formatCondition(field, clause.operator(), clause.value(), params));
            inner.addAll(relatedScopeSql(config, params));
            return String.format("%s IN (SELECT %s FROM %s WHERE %s)",
                    column(config.localKey()), identifier(config.foreignKey()), relatedTable, String.join(" AND ", inner));
        }

        if (type == Relation.BELONGS_TO_MANY) {
            String condition = formatCondition(relatedTable + "." + field, clause.operator(), clause.value(), params);
            return String.format("%s IN (SELECT %s.%s FROM %s JOIN %s ON %s.%s = %s.%s WHERE %s)",
                    column(config.localKey()), config.pivotTable(), identifier(config.foreignPivotKey()),
                    config.pivotTable(), relatedTable, relatedTable, identifier(config.foreignKey()),
                    config.pivotTable(), identifier(config.relatedPivotKey()), condition);
        }

        throw new UnsupportedOperationException("Where on relation fields not supported for relation type: " + type);
    }

    private String formatHas(String relation, boolean exists, Params params) {
        relationExist(relation);
        RelationConfig<?> config = this.wrapper.relations.get(relation);
        String relatedTable = config.relatedClass.table;
        String base = wrapper.table + "." + identifier(config.localKey());
        String sql;

        if (config.type == Relation.BELONGS_TO || config.type == Relation.HAS_ONE || config.type == Relation.HAS_MANY) {
            List<String> inner = new ArrayList<>();
            inner.add("has_rel." + identifier(config.foreignKey()) + " = " + base);
            inner.addAll(relatedScopeSql(config, params));
            sql = String.format("EXISTS (SELECT 1 FROM %s has_rel WHERE %s)", relatedTable, String.join(" AND ", inner));
        } else if (config.type == Relation.BELONGS_TO_MANY) {
            sql = String.format("EXISTS (SELECT 1 FROM %s has_pivot JOIN %s has_rel ON has_rel.%s = has_pivot.%s WHERE has_pivot.%s = %s)",
                    config.pivotTable(), relatedTable, identifier(config.foreignKey()),
                    identifier(config.relatedPivotKey()), identifier(config.foreignPivotKey()), base);
        } else {
            throw new UnsupportedOperationException("has()/doesntHave() not supported for relation type: " + config.type);
        }
        return exists ? sql : "NOT " + sql;
    }

    /** The related wrapper's global scopes (Laravel applies them inside whereHas/has too), unless the relation turned them off. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private List<String> relatedScopeSql(RelationConfig<?> config, Params params) {
        if (config.globalScopeOff()) {
            return List.of();
        }
        ReadQueryBuilder related = config.relatedClass.read();
        List<String> sql = new ArrayList<>();
        for (Object c : related.scopeConditions()) {
            sql.add(((Condition) c).toSql(related, params));
        }
        return sql;
    }

    private String orderByQuery() {
        return orderBy.isEmpty() ? "" : " ORDER BY " + String.join(", ", orderBy);
    }

    private String paginationQuery() {
        StringBuilder query = new StringBuilder();
        if (limit != null) {
            query.append(" LIMIT ").append(limit);
        }
        if (offset != null) {
            query.append(" OFFSET ").append(offset);
        }
        return query.toString();
    }

    // Helpers ------------------------------------------------------------------------------
    private Map<String, List<String>> bifurcateFields() {
        Map<String, List<String>> result = new HashMap<>();

        boolean selectAllBase = fields.isEmpty() || (fields.size() == 1 && fields.getFirst().equals("*"));

        if (selectAllBase) {
            result.put(wrapper.table, List.of("*"));
            for (String with : this.with) {
                result.put(with, List.of("*"));
            }
        } else {
            for (String field : this.fields) {
                if (field.contains(".")) {
                    String[] parts = field.split("\\.", 2);
                    String relation = parts[0].trim();
                    relationExist(relation);

                    result.computeIfAbsent(relation, k -> new ArrayList<>()).add(parts[1].trim());
                    if (!this.with.contains(relation)) {
                        this.with.add(relation);
                    }
                } else {
                    result.computeIfAbsent(wrapper.table, k -> new ArrayList<>()).add(field.trim());
                }
            }

            // The base query must also return the keys used to load each relation.
            for (String relation : this.with) {
                String key = wrapper.relations.get(relation).localKey();
                List<String> base = result.computeIfAbsent(wrapper.table, k -> new ArrayList<>());
                if (!base.contains(key)) {
                    base.add(key);
                }
            }

            result.replaceAll((k, v) -> v == null ? null : new ArrayList<>(new LinkedHashSet<>(v)));
        }

        return result;
    }

    private void relationExistCheck() {
        for (String relation : this.with) {
            relationExist(relation);
        }
    }

    private void relationExist(String relation) {
        if (!this.wrapper.relations.containsKey(relation)) {
            throw new IllegalArgumentException(
                    "Relation '" + relation + "' is not defined on " + this.wrapper.table
                            + ". Defined relations: " + new TreeSet<>(this.wrapper.relations.keySet()));
        }
    }

    // Internal types ---------------------------------------------------------------------------
    /** Collects bound values and hands out their placeholders. */
    static final class Params {
        final Map<String, Object> values = new LinkedHashMap<>();

        String bind(Object value) {
            String name = "p" + values.size();
            values.put(name, value);
            return ":" + name;
        }
    }

    private interface Condition {
        String toSql(ReadQueryBuilder<?> builder, Params params);
    }

    private record Where(WhereClause clause) implements Condition {
        public String toSql(ReadQueryBuilder<?> builder, Params params) {
            return builder.formatWhere(clause, params);
        }
    }

    private record Has(String relation, boolean exists) implements Condition {
        public String toSql(ReadQueryBuilder<?> builder, Params params) {
            return builder.formatHas(relation, exists, params);
        }
    }
}
