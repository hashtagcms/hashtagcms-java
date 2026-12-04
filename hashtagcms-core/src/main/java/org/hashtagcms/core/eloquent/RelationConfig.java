package org.hashtagcms.core.eloquent;

import lombok.Getter;
import lombok.experimental.Accessors;


@Accessors(fluent = true)
public class RelationConfig<V> {
    Relation type;
    EloquentWrapper<V> relatedClass;
    EloquentWrapper<?> intermediateClass;
    String relationName;

    @Getter
    private String foreignKey;

    @Getter
    private String localKey;

    @Getter
    private boolean globalScopeOff = false;

    @Getter
    private String pivotTable;

    @Getter
    private String foreignPivotKey;

    @Getter
    private String relatedPivotKey;

    private java.util.List<String> withPivot = new java.util.ArrayList<>();

    @Getter
    private ReadQueryBuilder<V> queryBuilder;

    /** Extra conditions for loading this relation (Laravel {@code with(['rel' => fn ($q) => ...])}). */
    @Getter
    private java.util.function.Consumer<ReadQueryBuilder<V>> constraint;
    // Fluent setters
    public RelationConfig foreignKey(String key) { this.foreignKey = key; return this; }
    public RelationConfig localKey(String key) { this.localKey = key; return this; }
    public RelationConfig disableGlobalScope() { this.globalScopeOff = true; return this; }
    public RelationConfig pivotTable(String table) { this.pivotTable = table; return this; }
    public RelationConfig foreignPivotKey(String key) { this.foreignPivotKey = key; return this; }
    public RelationConfig relatedPivotKey(String key) { this.relatedPivotKey = key; return this; }
    public java.util.List<String> withPivot() { return this.withPivot; }
    public RelationConfig withPivot(java.util.List<String> cols) {
        if (cols != null) this.withPivot.addAll(cols);
        return this;
    }
    public RelationConfig withPivot(String... cols) {
        if (cols != null) this.withPivot.addAll(java.util.Arrays.asList(cols));
        return this;
    }
    /**
     * @deprecated never applied; use {@link #constrain(java.util.function.Consumer)}, which adds
     * conditions to the query that loads this relation.
     */
    @Deprecated
    public RelationConfig queryBuilder(ReadQueryBuilder<V> builder) { this.queryBuilder = builder; return this; }

    /**
     * Adds conditions to every query that loads this relation, e.g.
     * {@code conf -> conf.constrain(q -> q.where("publish_status", Operator.EQUALS, 1))}.
     */
    public RelationConfig constrain(java.util.function.Consumer<ReadQueryBuilder<V>> constraint) {
        this.constraint = constraint;
        return this;
    }

    void type(Relation type) { this.type = type;}
    void relatedClass(EloquentWrapper<V> relatedClass) { this.relatedClass = relatedClass; }
    void relationName(String relationName) { this.relationName = relationName; }

    void intermediateClass(EloquentWrapper<?> intermediateRelation) {
        this.intermediateClass = intermediateRelation;
    }
}