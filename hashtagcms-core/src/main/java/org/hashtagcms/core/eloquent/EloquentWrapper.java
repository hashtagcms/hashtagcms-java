package org.hashtagcms.core.eloquent;

import org.hashtagcms.core.eloquent.scope.GlobalScope;
import org.hashtagcms.core.repo.GenericQueryRepository;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityManager;
import lombok.Getter;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.*;
import java.util.function.Consumer;

// TODO: Do we need to protect relations especially the case of hasOne ?
public class EloquentWrapper<T> {

    @Getter
    Class<T> parentClass;
    Map<String, RelationConfig> relations = new HashMap<>();
    String table;
    String primaryKey;
    List<String> primaryKeys;
    @Getter
    boolean publishStatusFieldPresent = false;
    Map<String, GlobalScope<T>> globalScopes = new LinkedHashMap<>();
    /** Columns never returned by {@link #read()} (Laravel {@code $hidden}), e.g. password hashes. */
    final Set<String> hidden = new HashSet<>();

    @Autowired
    private GenericQueryRepository genericQueryRepository;

    protected EloquentWrapper(Class<T> parentClass) {

        // Check if this class is a JPA Entity
        if (!parentClass.isAnnotationPresent(Entity.class)) {
            throw new IllegalArgumentException(
                    "Error: " + parentClass.getName() + " is not a JPA Entity. " +
                            "EloquentWrapper only accepts classes `annotated with @Entity."
            );
        }

        this.parentClass = parentClass;

        this.table = WrapperUtility.getTableName(parentClass);
        this.primaryKeys = List.copyOf(WrapperUtility.getPrimaryKeys(parentClass));
        this.primaryKey = this.primaryKeys.getFirst();
        this.publishStatusFieldPresent = WrapperUtility.isPublishStatusFieldPresent(parentClass);
    }

    // TODO: How to protect 1 to 1 relations.

    // HAS ONE VARIATIONS
    protected <V> void hasOne(final String relationName, final EloquentWrapper<V> relatedClass) {
        hasOne(relationName, relatedClass, conf -> {});
    }

    protected <V> void hasOne(final String relationName, final EloquentWrapper<V> relatedClass, final Consumer<RelationConfig<V>> relationConfig) {
        RelationConfig<V> config = new RelationConfig<>();
        relationConfig.accept(config);
        EloquentAssertions.pivotTableNotSupported(config, Relation.HAS_ONE);

        config.type(Relation.HAS_ONE);
        config.relatedClass(relatedClass);
        config.relationName(relationName);

        if (config.localKey() == null) {
            config.localKey(this.primaryKey);
        }

        if (config.foreignKey() == null) {
            config.foreignKey(Inflector.toSingular(this.table) + "_id");
        }

        relations.put(relationName, config);
    }

    // ---------------------------------------------------------------------------------

    // HAS MANY VARIATIONS

    protected <V> void hasMany(final String relationName, final EloquentWrapper<V> relatedClass) {
        hasMany(relationName, relatedClass, conf -> {});
    }

    protected <V>  void hasMany(final String relationName, final EloquentWrapper<V> relatedClass, final Consumer<RelationConfig<V>> relationConfig) {
        RelationConfig<V> config = new RelationConfig<>();
        relationConfig.accept(config);
        EloquentAssertions.pivotTableNotSupported(config, Relation.HAS_MANY);

        config.type(Relation.HAS_MANY);
        config.relatedClass(relatedClass);
        config.relationName(relationName);

        if (config.localKey() == null) {
            config.localKey(this.primaryKey);
        }

        if (config.foreignKey() == null) {
            config.foreignKey(Inflector.toSingular(this.table) + "_id");
        }

        relations.put(relationName, config);
    }

    // ---------------------------------------------------------------------------------

    // BELONGS TO VARIATIONS
    protected <V> void belongsTo(final String relationName, final EloquentWrapper<V> relatedClass) {
        belongsTo(relationName, relatedClass, conf -> {});

    }

    protected <V> void belongsTo(final String relationName, final EloquentWrapper<V> relatedClass, final Consumer<RelationConfig<V>> relationConfig) {
        RelationConfig<V> config = new RelationConfig<>();
        relationConfig.accept(config);
        EloquentAssertions.pivotTableNotSupported(config, Relation.BELONGS_TO);

        config.type(Relation.BELONGS_TO);
        config.relatedClass(relatedClass);
        config.relationName(relationName);

        if (config.localKey() == null) {
            config.localKey(Inflector.toSingular(relatedClass.table) + "_id");
        }

        if (config.foreignKey() == null) {
            config.foreignKey(relatedClass.primaryKey);
        }

        relations.put(relationName, config);
    }

    // ----------------------------------------------------------------------------------

    // BELONGS TO MANY VARIATIONS
    protected <V> void belongsToMany(final String relationName, final EloquentWrapper<V> relatedClass) {
        belongsToMany(relationName, relatedClass, conf -> {});
    }

    protected <V> void belongsToMany(final String relationName, final EloquentWrapper<V> relatedClass, final Consumer<RelationConfig<V>> relationConfig) {
        RelationConfig<V> config = new RelationConfig<>();
        relationConfig.accept(config);

        config.type(Relation.BELONGS_TO_MANY);
        config.relatedClass(relatedClass);
        config.relationName(relationName);

        if (config.localKey() == null) {
            config.localKey(this.primaryKey);
        }

        if (config.foreignKey() == null) {
            config.foreignKey(relatedClass.primaryKey);
        }

        if (config.foreignPivotKey() == null) {
            config.foreignPivotKey(Inflector.toSingular(this.table) + "_id");
        }

        if (config.relatedPivotKey() == null) {
            config.relatedPivotKey(Inflector.toSingular(relatedClass.table) + "_id");
        }

        if (config.pivotTable() == null) {
            String defaultPivotTable = java.util.stream.Stream.of(
                    Inflector.toSingular(this.table),
                    Inflector.toSingular(relatedClass.table))
                    .sorted()
                    .collect(java.util.stream.Collectors.joining("_"));
            config.pivotTable(defaultPivotTable);
        }

        relations.put(relationName, config);
    }

    // ------------------------------------------------------------------------------------

    // HAS ONE THROUGH VARIATIONS
    protected <V> void hasOneThrough(final String relationName, final EloquentWrapper<V> finalRelation, final EloquentWrapper<?> intermediateRelation) {
        hasOneThrough(relationName, finalRelation, intermediateRelation, conf -> {});
    }

    protected <V> void hasOneThrough(final String relationName, final EloquentWrapper<V> finalRelation, final EloquentWrapper<?> intermediateRelation,
                                 final Consumer<RelationConfig<V>> relationConfig) {

        if (!intermediateRelation.hasRelationWith(relationName, finalRelation)) {
            throw new IllegalArgumentException(String.format("Intermediate relation %s, must have a "
                            + "relation with the final relation %s, by name %s",
                    intermediateRelation.table, finalRelation.table, relationName));
        }

        RelationConfig<V> config = new RelationConfig<>();
        relationConfig.accept(config);

        config.type(Relation.HAS_ONE_THROUGH);
        config.relatedClass(finalRelation);
        config.relationName(relationName);
        config.intermediateClass(intermediateRelation);

        // Establish relation with intermediate relation
        config.localKey(primaryKey);
        config.foreignKey(Inflector.toSingular(this.table) + "_id");

        relations.put(relationName, config);
    }

    // ------------------------------------------------------------------------------------

    // HAS MANY THROUGH VARIATIONS
    protected <V> void hasManyThrough(final String relationName, final EloquentWrapper<V> finalRelation, final EloquentWrapper<?> intermediateRelation) {
        hasManyThrough(relationName, finalRelation, intermediateRelation, conf -> {});
    }

    protected <V> void hasManyThrough(final String relationName, final EloquentWrapper<V> finalRelation, final EloquentWrapper<?> intermediateRelation,
                                  final Consumer<RelationConfig<V>> relationConfig) {

        if (!intermediateRelation.hasRelationWith(relationName, finalRelation)) {
           throw new IllegalArgumentException(String.format("Intermediate relation %s, must have a "
                           + "relation with the final relation %s, by name %s",
                   intermediateRelation.table, finalRelation.table, relationName));
        }

        RelationConfig<V> config = new RelationConfig<>();
        relationConfig.accept(config);

        config.type(Relation.HAS_MANY_THROUGH);
        config.relatedClass(finalRelation);
        config.relationName(relationName);
        config.intermediateClass(intermediateRelation);

        // Establish relation with intermediate relation
        config.localKey(primaryKey);
        config.foreignKey(Inflector.toSingular(this.table) + "_id");

        relations.put(relationName, config);
    }

    // ------------------------------------------------------------------------------------

    protected void addGlobalScope(String name, GlobalScope<T> scope) {
        this.globalScopes.put(name, scope);
    }

    /**
     * Limits every query to the site chosen in the admin (Laravel {@code SiteScope}); see
     * {@link org.hashtagcms.core.eloquent.scope.SiteScope}. Skip it per query with
     * {@code read().withoutGlobalScope("site")}.
     */
    protected void enableSiteScope() {
        addGlobalScope("site", new org.hashtagcms.core.eloquent.scope.SiteScope<>());
    }

    /**
     * Columns that {@link #read()} never returns and the admin search can't filter on
     * (Laravel {@code $hidden}). Use it for secrets such as password hashes and tokens.
     */
    protected void hidden(String... columns) {
        for (String c : columns) {
            if (c != null && !c.isBlank()) {
                hidden.add(c.trim().toLowerCase());
            }
        }
    }

    /** True when the column is declared {@link #hidden(String...) hidden} on this wrapper. */
    public boolean isHidden(String column) {
        return column != null && hidden.contains(column.trim().toLowerCase());
    }

    protected void enableSoftDelete() {
        addGlobalScope("softDelete", builder -> {
            builder.whereNull(Constants.DELETED_AT);
        });
    }

    public ReadQueryBuilder<T> read() {
        return new ReadQueryBuilder<T>(this, genericQueryRepository);
    }

    public GenericQueryRepository getGenericQueryRepository() {
        return this.genericQueryRepository;
    }

    public void setGenericQueryRepository(GenericQueryRepository genericQueryRepository) {
        this.genericQueryRepository = genericQueryRepository;
    }

    public boolean hasRelationWith(String relationName, EloquentWrapper relationWrapper) {
        return relations.containsKey(relationName) && relations.get(relationName).relatedClass.equals(relationWrapper);
    }

    public Map<String, RelationConfig> getRelations() {
        return relations;
    }

    /** The primary key column; for a composite key, its first column (see {@link #getPrimaryKeys()}). */
    public String getPrimaryKey() {
        return primaryKey;
    }

    /** Every primary key column, in order. More than one for a composite ({@code @EmbeddedId}) key. */
    public List<String> getPrimaryKeys() {
        return primaryKeys;
    }

    public boolean hasCompositeKey() {
        return primaryKeys.size() > 1;
    }

    /** Names of the global scopes registered on this wrapper (e.g. {@code softDelete}, {@code site}, {@code lang}). */
    public Set<String> getGlobalScopeNames() {
        return Collections.unmodifiableSet(globalScopes.keySet());
    }
}
