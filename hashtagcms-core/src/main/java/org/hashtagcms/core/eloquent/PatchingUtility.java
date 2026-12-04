package org.hashtagcms.core.eloquent;

import org.springframework.util.CollectionUtils;

import java.util.*;
import java.util.stream.Collectors;

@SuppressWarnings({"unchecked", "deprecation"})
public class PatchingUtility {

    public static void patch(final String relation, final List<String> fields, final RelationConfig config, List<Map<String, Object>> parentData) {
        if (CollectionUtils.isEmpty(fields) || CollectionUtils.isEmpty(parentData)) {
            return;
        }

        Relation type = config.type;

        if (type == Relation.HAS_ONE || type == Relation.HAS_MANY) {
            patchDirectRelation(relation, fields, config, parentData);
        } else if (type == Relation.BELONGS_TO){
            patchDirectRelation(relation, fields, config, parentData);
        } else if (type == Relation.BELONGS_TO_MANY) {
            patchPivotRelation(relation, fields, config, parentData);
        } else if (type == Relation.HAS_MANY_THROUGH) {
            patchThroughRelation(relation, fields, config, parentData);
        } else if (type == Relation.HAS_ONE_THROUGH) {
            patchThroughRelation(relation, fields, config, parentData);
        } else {
            throw new RuntimeException("Invalid relation type: " + type);
        }
    }

    private static void patchDirectRelation(final String relation,
                                            final List<String> fields,
                                            final RelationConfig config,
                                            final List<Map<String, Object>> parentData) {

        boolean isSingle = (config.type == Relation.HAS_ONE || config.type == Relation.BELONGS_TO);

        // Get Ids
        Set<Object> ids = parentData.stream()
                .map(m -> getCaseInsensitive(m, config.localKey()))
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        if (ids.isEmpty()) {
            parentData.forEach(p -> p.put(relation, isSingle ? null : Collections.emptyList()));
            return;
        }

        // Get Related Data
        EloquentWrapper relatedWrapper = config.relatedClass;
        List<String> finalFields = new ArrayList<>(fields);
        finalFields.add(config.foreignKey());

        List<Map<String, Object>> childData = relationQuery(config, relatedWrapper)
                .select(finalFields)
                .whereIn(config.foreignKey(), ids)
                .get();

        // Transform Child Data with normalized keys
        Map<Object, List<Map<String, Object>>> childDataMap = transformToMapOfList(config.foreignKey(), childData);

        // Patch to parent data
        parentData.forEach(p -> {
            Object id = normalizeKey(getCaseInsensitive(p, config.localKey()));
            List<Map<String, Object>> relatedData = id != null ? childDataMap.get(id) : null;
            if (isSingle) {
                Map<String, Object> single = (relatedData != null && !relatedData.isEmpty()) ? relatedData.get(0) : null;
                p.put(relation, single);
            } else {
                p.put(relation, relatedData != null ? relatedData : Collections.emptyList());
            }
        });
    }

    private static void patchThroughRelation(final String relation,
                                                    final List<String> fields,
                                                    final RelationConfig config,
                                                    final List<Map<String, Object>> parentData) {
        boolean isSingle = (config.type == Relation.HAS_ONE_THROUGH);

        // Get Ids
        Set<Object> ids = parentData.stream()
                .map(m -> getCaseInsensitive(m, config.localKey()))
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        if (ids.isEmpty()) {
            parentData.forEach(p -> p.put(relation, isSingle ? null : Collections.emptyList()));
            return;
        }

        // Get Intermediate Data
        EloquentWrapper intermediateWrapper = config.intermediateClass;
        RelationConfig intermediateConfig = (RelationConfig) intermediateWrapper.relations.get(relation);

        List<String> interFields = List.of(config.foreignKey(), intermediateConfig.localKey());
        List<Map<String, Object>> intermediateData = intermediateWrapper.read()
                .select(interFields)
                .whereIn(config.foreignKey(), ids)
                .get();

        // Transform Intermediate Data
        Map<Object, List<Map<String, Object>>> intermediateDataMap = transformToMapOfList(config.foreignKey(), intermediateData);

        // Get Final Data
        EloquentWrapper finalWrapper = config.relatedClass;
        RelationConfig finalConfig = (RelationConfig) intermediateWrapper.relations.get(relation);

        Set<Object> finalIds = intermediateData.stream()
                .map(m -> getCaseInsensitive(m, finalConfig.localKey()))
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        if (finalIds.isEmpty()) {
            parentData.forEach(p -> p.put(relation, isSingle ? null : Collections.emptyList()));
            return;
        }

        List<String> finalFields = new ArrayList<>(fields);
        finalFields.add(finalConfig.foreignKey());

        List<Map<String, Object>> finalData = relationQuery(config, finalWrapper)
                .select(finalFields)
                .whereIn(finalConfig.foreignKey(), finalIds)
                .get();

        Map<Object, List<Map<String, Object>>> finalDataMap = transformToMapOfList(finalConfig.foreignKey(), finalData);

        parentData.forEach(p -> {
            Object id = normalizeKey(getCaseInsensitive(p, config.localKey()));
            List<Map<String, Object>> interDataList = id != null ? intermediateDataMap.get(id) : null;
            if (CollectionUtils.isEmpty(interDataList)) {
                p.put(relation, isSingle ? null : Collections.emptyList());
                return;
            }

            List<Map<String, Object>> relatedData = interDataList.stream()
                    .map(interData -> {
                        Object finalId = normalizeKey(getCaseInsensitive(interData, finalConfig.localKey()));
                        return finalId != null ? finalDataMap.get(finalId) : null;
                    })
                    .filter(Objects::nonNull)
                    .flatMap(List::stream)
                    .collect(Collectors.toList());

            if (isSingle) {
                Map<String, Object> single = (relatedData != null && !relatedData.isEmpty()) ? relatedData.get(0) : null;
                p.put(relation, single);
            } else {
                p.put(relation, relatedData);
            }
        });

    }

    private static void patchPivotRelation(final String relation,
                                           final List<String> fields,
                                           final RelationConfig config,
                                           final List<Map<String, Object>> parentData) {
        String localKey = config.localKey();
        Set<Object> parentIds = parentData.stream()
                .map(m -> m.get(localKey))
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        if (parentIds.isEmpty()) {
            parentData.forEach(p -> p.put(relation, Collections.emptyList()));
            return;
        }

        String pivotTable = config.pivotTable();
        String foreignPivotKey = config.foreignPivotKey();
        String relatedPivotKey = config.relatedPivotKey();

        Set<String> pivotSelectCols = new LinkedHashSet<>();
        pivotSelectCols.add(foreignPivotKey);
        pivotSelectCols.add(relatedPivotKey);
        if (config.withPivot() != null && !config.withPivot().isEmpty()) {
            pivotSelectCols.addAll(config.withPivot());
        }

        EloquentWrapper<?> relatedWrapper = config.relatedClass;
        org.hashtagcms.core.repo.GenericQueryRepository queryRepo = relatedWrapper.getGenericQueryRepository();
        if (queryRepo == null) {
            throw new IllegalStateException("GenericQueryRepository not available on " + relatedWrapper.getParentClass().getSimpleName());
        }

        Map<String, Object> params = new LinkedHashMap<>();
        List<String> placeholders = new ArrayList<>();
        for (Object id : parentIds) {
            String name = "p" + params.size();
            params.put(name, id);
            placeholders.add(":" + name);
        }

        String pivotQuery = "SELECT " + pivotSelectCols.stream().map(ReadQueryBuilder::identifier).collect(Collectors.joining(", ")) +
                " FROM " + ReadQueryBuilder.identifier(pivotTable) +
                " WHERE " + ReadQueryBuilder.identifier(foreignPivotKey) + " IN (" + String.join(", ", placeholders) + ")";

        List<Map<String, Object>> pivotRows = queryRepo.runQuery(pivotQuery, params);

        if (pivotRows == null || pivotRows.isEmpty()) {
            parentData.forEach(p -> p.put(relation, Collections.emptyList()));
            return;
        }

        Map<Object, List<Map<String, Object>>> parentToPivotRows = new HashMap<>();
        Set<Object> relatedIds = new HashSet<>();

        for (Map<String, Object> row : pivotRows) {
            Object parentId = row.get(foreignPivotKey);
            if (parentId == null) {
                // Check case-insensitive key
                for (Map.Entry<String, Object> e : row.entrySet()) {
                    if (e.getKey().equalsIgnoreCase(foreignPivotKey)) {
                        parentId = e.getValue();
                        break;
                    }
                }
            }
            Object relatedId = row.get(relatedPivotKey);
            if (relatedId == null) {
                for (Map.Entry<String, Object> e : row.entrySet()) {
                    if (e.getKey().equalsIgnoreCase(relatedPivotKey)) {
                        relatedId = e.getValue();
                        break;
                    }
                }
            }

            if (parentId != null && relatedId != null) {
                parentToPivotRows.computeIfAbsent(parentId, k -> new ArrayList<>()).add(row);
                relatedIds.add(relatedId);
            }
        }

        List<String> finalFields = (fields != null && !fields.isEmpty()) ? new ArrayList<>(fields) : new ArrayList<>(List.of("*"));
        if (!finalFields.contains("*") && !finalFields.contains(config.foreignKey())) {
            finalFields.add(config.foreignKey());
        }

        List<Map<String, Object>> relatedData = relationQuery(config, relatedWrapper)
                .select(finalFields)
                .whereIn(config.foreignKey(), relatedIds)
                .get();

        Map<Object, Map<String, Object>> relatedMap = new HashMap<>();
        for (Map<String, Object> entity : relatedData) {
            Object key = entity.get(config.foreignKey());
            if (key != null) {
                relatedMap.put(key, entity);
            }
        }

        for (Map<String, Object> parent : parentData) {
            Object pId = parent.get(localKey);
            List<Map<String, Object>> attached = new ArrayList<>();
            List<Map<String, Object>> pRows = parentToPivotRows.get(pId);
            if (pRows == null && pId != null) {
                for (Map.Entry<Object, List<Map<String, Object>>> entry : parentToPivotRows.entrySet()) {
                    if (String.valueOf(entry.getKey()).equals(String.valueOf(pId))) {
                        pRows = entry.getValue();
                        break;
                    }
                }
            }

            if (pRows != null) {
                for (Map<String, Object> pivotRow : pRows) {
                    Object relId = pivotRow.get(relatedPivotKey);
                    if (relId == null) {
                        for (Map.Entry<String, Object> e : pivotRow.entrySet()) {
                            if (e.getKey().equalsIgnoreCase(relatedPivotKey)) {
                                relId = e.getValue();
                                break;
                            }
                        }
                    }
                    Map<String, Object> entity = relatedMap.get(relId);
                    if (entity == null && relId != null) {
                        for (Map.Entry<Object, Map<String, Object>> entEntry : relatedMap.entrySet()) {
                            if (String.valueOf(entEntry.getKey()).equals(String.valueOf(relId))) {
                                entity = entEntry.getValue();
                                break;
                            }
                        }
                    }
                    if (entity != null) {
                        Map<String, Object> entityCopy = new LinkedHashMap<>(entity);
                        Map<String, Object> pivotMap = new LinkedHashMap<>();
                        for (String col : pivotSelectCols) {
                            Object colVal = pivotRow.get(col);
                            if (colVal == null) {
                                for (Map.Entry<String, Object> e : pivotRow.entrySet()) {
                                    if (e.getKey().equalsIgnoreCase(col)) {
                                        colVal = e.getValue();
                                        break;
                                    }
                                }
                            }
                            pivotMap.put(col, colVal);
                        }
                        entityCopy.put("pivot", pivotMap);
                        attached.add(entityCopy);
                    }
                }
            }
            parent.put(relation, attached);
        }
    }

    /**
     * Query that loads a relation's rows: the related wrapper's query, without its global
     * scopes when the relation turned them off ({@code disableGlobalScope()}), plus the
     * relation's own constraint.
     */
    private static ReadQueryBuilder relationQuery(final RelationConfig config, final EloquentWrapper<?> wrapper) {
        ReadQueryBuilder builder = wrapper.read();
        if (config.globalScopeOff()) {
            builder.withoutGlobalScopes();
        }
        if (config.constraint() != null) {
            config.constraint().accept(builder);
        }
        return builder;
    }

    private static Map<Object, List<Map<String, Object>>> transformToMapOfList(String key, List<Map<String, Object>> childData) {
        Map<Object, List<Map<String, Object>>> map = new HashMap<>();
        if (childData == null) return map;
        for (Map<String, Object> child : childData) {
            Object val = normalizeKey(getCaseInsensitive(child, key));
            if (val != null) {
                map.computeIfAbsent(val, k -> new ArrayList<>()).add(child);
            }
        }
        return map;
    }

    private static Object normalizeKey(Object val) {
        if (val == null) return null;
        if (val instanceof Number n) {
            return n.longValue();
        }
        return val.toString();
    }

    private static Object getCaseInsensitive(Map<String, Object> map, String key) {
        if (map == null || key == null) return null;
        Object val = map.get(key);
        if (val != null) return val;
        for (Map.Entry<String, Object> e : map.entrySet()) {
            if (e.getKey().equalsIgnoreCase(key) ||
                e.getKey().replace("_", "").equalsIgnoreCase(key.replace("_", ""))) {
                return e.getValue();
            }
        }
        return null;
    }

}
