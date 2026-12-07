package org.hashtagcms.core.repo;

import org.hashtagcms.support.config.Constants;
import org.hashtagcms.core.dto.ManyToManyRshipMeta;
import org.hashtagcms.core.dto.RshipMeta;
import org.hashtagcms.core.dto.SimpleRshipMeta;
import org.hashtagcms.core.model.BaseEntity;
import org.hashtagcms.core.model.PlatformSite;
import org.hashtagcms.core.model.SiteLang;
import org.hashtagcms.core.repo.helper.RelationshipProcessor;
import org.hashtagcms.core.repo.helper.SqlQueryBuilder;
import jakarta.persistence.EntityManager;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.transaction.Transactional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.stereotype.Repository;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Repository
public class GenericUpdateRepository<T, ID> {

    @Autowired
    protected EntityManager em;  // protected so GenericCRUDRepository can use it

    @Autowired
    private ConversionUtil conversionUtil;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private SqlQueryBuilder sqlQueryBuilder;

    @Autowired
    private NamedParameterJdbcTemplate namedParameterJdbcTemplate;

    @Autowired
    private RelationshipProcessor relationshipProcessor;

    @Autowired
    private org.hashtagcms.core.repo.helper.CmsPivotSyncHandler cmsPivotSyncHandler;

    // ─── Public API ─────────────────────────────────────────────────────────────

    /**
     * Persists (insert or update) a fully-populated entity via JPA. {@code merge}
     * handles both a new transient entity (insert) and a detached/managed one
     * (update), returning the managed copy.
     */
    @Transactional
    public void saveEntity(T entity) {
        // NOTE: must not be 'final' — this @Transactional method is invoked through a
        // CGLIB proxy; a final method cannot be overridden by the proxy and would run
        // on the (un-injected) proxy instance, NPE-ing on autowired fields.
        em.merge(entity);
    }

    /**
     * Saves entity data (and optionally lang / site / platform pivot rows).
     * rshipMeta and columnNames are resolved internally — callers no longer
     * need to pass them.
     *
     * @return the saved record's id (the new id on insert)
     */
    @SuppressWarnings("unchecked")
    @Transactional
    public ID saveDataAll(
            Class<T> clazz,
            Map<String, Object> data,
            Map<String, Object> langData,
            Map<String, Object> siteData,
            Map<String, Object> platformData,
            ID... id) {

        Map<String, RshipMeta> rshipMetaMap = relationshipProcessor.getDataWithInfo(clazz);
        Map<String, String> columnNames = relationshipProcessor.getColumnNames(clazz);

        if (id != null && id.length != 0) {
            return saveDataAll(clazz, id[0], data, langData, siteData, platformData, rshipMetaMap, columnNames, false);
        }
        return saveDataAll(clazz, null, data, langData, siteData, platformData, rshipMetaMap, columnNames, false);
    }

    // ─── Internal Save Logic ────────────────────────────────────────────────────

    @Transactional
    public ID saveDataAll(final Class<T> clazz, final ID id,
                            final Map<String, Object> data,
                            final Map<String, Object> langData,
                            final Map<String, Object> siteData,
                            final Map<String, Object> platformData,
                            final Map<String, RshipMeta> rshipMetaMap,
                            final Map<String, String> columnNames,
                            final boolean changeAllLangs) {

        boolean isInsert = id == null;
        if (isInsert) {
            final ID savedId;
            try {
                T entity = clazz.getDeclaredConstructor().newInstance();
                BaseEntity<ID> savedEntity = saveEntityFromMap(entity, data, rshipMetaMap, columnNames);
                savedId = savedEntity.getPrimaryKey();
            } catch (NoSuchMethodException | InstantiationException | IllegalAccessException
                     | InvocationTargetException ex) {
                throw new RuntimeException(
                        String.format("Error initialising entity %s", clazz.getSimpleName()));
            }
            cmsPivotSyncHandler.syncCmsPivots(clazz, savedId, langData, siteData, platformData, rshipMetaMap, changeAllLangs, true);
            return savedId;
        } else {
            T dbEntity = getEntity(clazz, id);
            if (dbEntity == null) {
                throw new RuntimeException(
                        String.format("No %s entity with id: %s", clazz.getSimpleName(), id));
            }
            saveEntityFromMap(dbEntity, data, rshipMetaMap, columnNames);
            cmsPivotSyncHandler.syncCmsPivots(clazz, id, langData, siteData, platformData, rshipMetaMap, changeAllLangs, false);
            return id;
        }
    }

    // ─── Generic Pivot Operations ───────────────────────────────────────────────

    /**
     * Synchronizes a many-to-many pivot table for an entity:
     * Removes existing associations for the foreignKey, then inserts new rows for each related ID.
     */
    @Transactional
    public void syncPivot(String pivotTable, String foreignKey, Object foreignId,
                          String relatedKey, Collection<?> relatedIds,
                          Map<String, Object> extraColumns) {
        if (pivotTable == null || foreignKey == null || foreignId == null || relatedKey == null) {
            return;
        }
        String deleteSql = "DELETE FROM " + pivotTable + " WHERE " + foreignKey + " = ?";
        jdbcTemplate.update(deleteSql, foreignId);

        if (relatedIds == null || relatedIds.isEmpty()) {
            return;
        }

        List<Map<String, Object>> rows = new ArrayList<>();
        for (Object relId : relatedIds) {
            Map<String, Object> row = new HashMap<>();
            row.put(foreignKey, foreignId);
            row.put(relatedKey, relId);
            if (extraColumns != null) {
                row.putAll(extraColumns);
            }
            rows.add(row);
        }
        insertRawBatch(pivotTable, rows);
    }

    /**
     * Attaches a single association to a pivot table.
     */
    @Transactional
    public void attachPivot(String pivotTable, String foreignKey, Object foreignId,
                            String relatedKey, Object relatedId,
                            Map<String, Object> extraColumns) {
        Map<String, Object> row = new HashMap<>();
        row.put(foreignKey, foreignId);
        row.put(relatedKey, relatedId);
        if (extraColumns != null) {
            row.putAll(extraColumns);
        }
        insertRaw(pivotTable, row);
    }

    /**
     * Detaches associations from a pivot table.
     */
    @Transactional
    public void detachPivot(String pivotTable, String foreignKey, Object foreignId,
                            String relatedKey, Object relatedId) {
        if (relatedId != null) {
            String sql = "DELETE FROM " + pivotTable + " WHERE " + foreignKey + " = ? AND " + relatedKey + " = ?";
            jdbcTemplate.update(sql, foreignId, relatedId);
        } else {
            String sql = "DELETE FROM " + pivotTable + " WHERE " + foreignKey + " = ?";
            jdbcTemplate.update(sql, foreignId);
        }
    }

    // ─── Entity field mapping ────────────────────────────────────────────────────

    /**
     * Maps a raw key/value map onto an entity object then persists it via JPA.
     * Handles both direct fields and relationship foreign-key patterns (e.g. zone_id).
     */
    @SuppressWarnings("unchecked")
    private BaseEntity<ID> saveEntityFromMap(T entity, Map<String, Object> data,
                                             Map<String, RshipMeta> relationshipMetaMap,
                                             Map<String, String> columnNames) {
        String entityName = entity.getClass().getSimpleName();

        for (Map.Entry<String, Object> entry : data.entrySet()) {
            String fieldName = entry.getKey();
            Object rawValue = entry.getValue();
            if ("id".equals(fieldName)) continue;

            try {
                if (columnNames.containsKey(fieldName)) {
                    Field field = entity.getClass().getDeclaredField(columnNames.get(fieldName));
                    field.setAccessible(true);
                    Object converted = conversionUtil.convertValue(field.getType(), rawValue, fieldName);
                    field.set(entity, converted);

                } else if (fieldName.contains("_")
                        && relationshipMetaMap.containsKey(fieldName.split("_")[0])) {

                    String[] parts = fieldName.split("_", 2);
                    String relationshipName = parts[0];
                    String relatedIdFieldName = parts[1];
                    RshipMeta meta = relationshipMetaMap.get(relationshipName);

                    if (OneToOne.class.getSimpleName().equals(meta.getRelationshipType())
                            || ManyToOne.class.getSimpleName().equals(meta.getRelationshipType())) {

                        Class<?> relatedClass = meta.getFieldType();
                        Field relatedIdField = relatedClass.getDeclaredField(relatedIdFieldName);
                        relatedIdField.setAccessible(true);
                        Object convertedId = conversionUtil.convertValue(
                                relatedIdField.getType(), rawValue, relatedIdFieldName);
                        Object relatedEntity = null;
                        if (convertedId != null && !convertedId.equals(0) && !convertedId.equals(0L) && !"0".equals(convertedId.toString())) {
                            relatedEntity = em.find(relatedClass, convertedId);
                            if (relatedEntity == null) {
                                log.warn("No {} found with {} = {} while saving {}",
                                        relatedClass.getSimpleName(), relatedIdFieldName, rawValue, entityName);
                            }
                        }
                        Field entityField = entity.getClass().getDeclaredField(relationshipName);
                        entityField.setAccessible(true);
                        entityField.set(entity, relatedEntity);
                    } else {
                        log.warn("Unsupported relationship type '{}' for field {} in entity {}",
                                meta.getRelationshipType(), fieldName, entityName);
                    }
                } else {
                    log.debug("Unmapped field '{}' in entity {}, ignoring", fieldName, entityName);
                }
            } catch (NoSuchFieldException nsfe) {
                throw new RuntimeException(
                        String.format("Field '%s' not found in %s", fieldName, entityName), nsfe);
            } catch (IllegalAccessException iae) {
                throw new RuntimeException(
                        String.format("Cannot access field '%s' in %s", fieldName, entityName), iae);
            } catch (RuntimeException rex) {
                throw rex;
            } catch (Exception ex) {
                throw new RuntimeException(String.format(
                        "Unexpected error processing field '%s' in %s", fieldName, entityName), ex);
            }
        }

        // Persist via JPA (merge handles insert of a new entity and update of an
        // existing one, returning the managed instance with its generated id).
        return (BaseEntity<ID>) em.merge(entity);
    }

    // ─── Raw JDBC helpers (pivot tables) ────────────────────────────────────────

    private void insertRawBatch(String tableName, List<Map<String, Object>> rows) {
        if (rows.isEmpty()) return;
        rows.forEach(this::sanitizeRow);
        new SimpleJdbcInsert(jdbcTemplate).withTableName(tableName)
                .executeBatch(rows.toArray(new Map[0]));
    }

    private void insertRaw(String tableName, Map<String, Object> row) {
        if (row.isEmpty()) return;
        sanitizeRow(row);
        new SimpleJdbcInsert(jdbcTemplate).withTableName(tableName).execute(row);
    }

    private int updateRaw(String tableName, Map<String, Object> row, List<String> keyColumns) {
        sanitizeRow(row);
        Set<String> updateColumns = new HashSet<>(row.keySet());
        keyColumns.forEach(updateColumns::remove);
        if (updateColumns.isEmpty()) {
            log.info("Nothing to update in {}", tableName);
            return -1;
        }
        String sql = sqlQueryBuilder.buildUpdateSql(tableName, updateColumns, keyColumns);
        MapSqlParameterSource params = new MapSqlParameterSource();
        updateColumns.forEach(col -> params.addValue(col, row.get(col)));
        keyColumns.forEach(col -> params.addValue(col, row.get(col)));
        return namedParameterJdbcTemplate.update(sql, params);
    }

    private void sanitizeRow(Map<String, Object> row) {
        if (row == null) return;
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            Object val = entry.getValue();
            // A plain java.util.Date goes to the driver through setObject: SQLite then stores its toString()
            // ("Mon Dec 07 02:22:28 UTC 2026"), which Hibernate can't read back. A Timestamp is stored properly
            // on every database.
            if (val instanceof java.util.Date d && !(val instanceof java.sql.Timestamp)
                    && !(val instanceof java.sql.Date) && !(val instanceof java.sql.Time)) {
                entry.setValue(new java.sql.Timestamp(d.getTime()));
                continue;
            }
            if (val instanceof java.time.LocalDateTime ldt) {
                entry.setValue(java.sql.Timestamp.valueOf(ldt));
                continue;
            }
            if (val instanceof String s && s.trim().isEmpty()) {
                String key = entry.getKey();
                if ("target".equalsIgnoreCase(key) || "link_relation".equalsIgnoreCase(key)
                        || "markup_type".equalsIgnoreCase(key) || "direction".equalsIgnoreCase(key)
                        || "menu_type".equalsIgnoreCase(key) || "method_type".equalsIgnoreCase(key)) {
                    entry.setValue(null);
                }
            }
        }
    }

    private List<Map<String, Object>> getRows(String tableName, Map<String, Object> criteria) {
        StringBuilder sql = new StringBuilder("SELECT * FROM ").append(tableName);
        if (criteria != null && !criteria.isEmpty()) {
            sql.append(" WHERE ");
            sql.append(criteria.keySet().stream()
                    .map(k -> k + " = ?")
                    .collect(Collectors.joining(" AND ")));
        }
        Object[] params = criteria != null ? criteria.values().toArray() : new Object[0];
        return jdbcTemplate.queryForList(sql.toString(), params);
    }

    // ─── JPA helpers ────────────────────────────────────────────────────────────

    public List<SiteLang> getLangsRelatedToSite(Long siteId) {
        return cmsPivotSyncHandler.getLangsRelatedToSite(siteId);
    }

    private T getEntity(Class<T> clazz, ID id) {
        return em.find(clazz, id);
    }

    // ─── Utilities ───────────────────────────────────────────────────────────────

    private String resolveTableName(RshipMeta rshipMeta) {
        if (rshipMeta instanceof SimpleRshipMeta s) return s.getOtherTable();
        if (rshipMeta instanceof ManyToManyRshipMeta m) return m.getJoinTable();
        throw new IllegalArgumentException("Unknown RshipMeta type: " + rshipMeta.getClass());
    }

    private void isRelationshipPresent(Map<String, RshipMeta> rshipMetaMap,
                                       Class<T> clazz, String name) {
        if (!rshipMetaMap.containsKey(name)) {
            throw new RuntimeException(String.format(
                    "'%s' relationship not declared in %s", name, clazz.getSimpleName()));
        }
    }
}
