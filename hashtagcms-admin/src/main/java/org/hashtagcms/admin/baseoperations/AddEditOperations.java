package org.hashtagcms.admin.baseoperations;

import org.hashtagcms.admin.baseoperations.dto.ListingInfo;
import org.hashtagcms.admin.config.AdminUiConfig;
import org.hashtagcms.admin.service.PermissionService;
import org.hashtagcms.admin.service.SiteAccessGuard;
import org.hashtagcms.core.repo.GenericUpdateRepository;
import jakarta.persistence.EntityManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import org.hashtagcms.core.eloquent.Operator;
import org.hashtagcms.core.eloquent.ReadQueryBuilder;

import java.lang.reflect.Field;
import java.util.*;
import java.util.function.Supplier;

@Service
@Slf4j
public class AddEditOperations<T, ID> {

    @Autowired
    private AdminUiConfig uiConfig;

    @Autowired
    private GenericUpdateRepository<T, ID> genericUpdateRepository;

    @Autowired
    private PermissionService permissionService;

    @Autowired
    private ListingOperations<T, ID> listingOperations;

    @Autowired
    private EntityManager em;

    /** Multi-site isolation; optional so unit tests built with mocks keep working. */
    @Autowired(required = false)
    private SiteAccessGuard siteAccessGuard;

    /** Admin audit trail (PHP QueryLogger); optional so mock-built tests keep working. */
    @Autowired(required = false)
    private org.hashtagcms.admin.service.AuditLogger auditLogger;

    /** Fires CmsDataChanged after a save or publish; optional so mock-built tests keep working. */
    @Autowired(required = false)
    private org.hashtagcms.admin.events.CmsEvents cmsEvents;

    /** The signed-in admin, for the audit entry of a save. */
    @Autowired(required = false)
    private UserOperations userOperations;

    private boolean canAccess(Object record) {
        return siteAccessGuard == null || siteAccessGuard.canAccessRecord(record);
    }

    /**
     * Prepares the view model for the add/edit Thymeleaf template.
     */
    public Map<String, Object> createFormResponse(ListingInfo<T> info, ID id,
                                                  Map<String, Supplier<Object>> bindDataWithAddEdit) {
        Map<String, Object> response = new HashMap<>();

        if (bindDataWithAddEdit != null) {
            bindDataWithAddEdit.forEach((k, v) -> {
                if (v != null) response.put(k, v.get());
            });
        }
        response.put("backURL", info.basePath2());
        response.put("moduleName", capitalize(info.moduleName()));

        if (id != null) {
            Object entity = getEditData(info, id);
            response.put("data", entity);
            response.put("results", entity);
            response.put("actionPerformed", "edit");
            response.put("id", id);
        } else {
            response.put("actionPerformed", "add");
        }

        return response;
    }

    /**
     * Prepares JSON data for the /edit?id={id} endpoint.
     */
    public Map<String, Object> createEditJsonResponse(ListingInfo<T> info, ID id,
                                                      Map<String, Supplier<Object>> bindDataWithAddEdit) {
        Map<String, Object> response = new HashMap<>();
        if (id != null) {
            Object entity = getEditData(info, id);
            if (entity != null) {
                response.put(info.dataSourceClass().getSimpleName().toLowerCase(), entity);
                response.put("data", entity);
                response.put("results", entity);
            }
        }
        if (bindDataWithAddEdit != null) {
            bindDataWithAddEdit.forEach((k, v) -> {
                if (v != null) response.put(k, v.get());
            });
        }
        return response;
    }

    /**
     * Toggles or sets the publishStatus on an entity.
     */
    public ResponseEntity<Object> publish(ListingInfo<T> info, ID id, Optional<Byte> status,
                                          Long page, Long userId) {
        if (userId != null && !permissionService.can(userId, info.moduleName(), "publish")) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "Access Denied"));
        }

        T entity = findEntity(info, id);
        if (entity == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Entity not found with id: " + id));
        }
        if (!canAccess(entity)
                || (userId != null && !permissionService.can(userId, info.moduleName(), "publish", entity))) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "Access Denied"));
        }

        byte newStatus = 1;
        try {
            Field f = findField(info.dataSourceClass(), "publishStatus");
            if (f != null) {
                f.setAccessible(true);
                byte currentVal = 0;
                Object val = f.get(entity);
                if (val instanceof Number n) {
                    currentVal = n.byteValue();
                }
                if (status.isPresent()) {
                    // Following PHP logic: if received status == 0, toggle to 1; if 1, toggle to 0
                    newStatus = (status.get() == 0) ? (byte) 1 : (byte) 0;
                } else {
                    newStatus = (currentVal == 0) ? (byte) 1 : (byte) 0;
                }
                f.set(entity, asFieldType(f.getType(), newStatus));
                genericUpdateRepository.saveEntity(entity);
                if (cmsEvents != null) {
                    Map<String, Object> after = new LinkedHashMap<>();
                    after.put("publish_status", newStatus);
                    Map<String, Object> snap = org.hashtagcms.admin.events.CmsEvents.snapshot(entity);
                    if (snap != null && snap.get("site_id") != null) after.put("site_id", snap.get("site_id"));
                    cmsEvents.admin(newStatus == 1 ? org.hashtagcms.core.event.CmsDataChanged.PUBLISHED
                                    : org.hashtagcms.core.event.CmsDataChanged.UNPUBLISHED,
                            info.moduleName(), id, after, Map.of("publish_status", currentVal), info.dataSource());
                }
                if (auditLogger != null) {
                    auditLogger.log("publish", info.moduleName(),
                            Map.of("table", info.dataSourceClass().getSimpleName(), "id", String.valueOf(id)),
                            Map.of("publish_status", newStatus), id, userId);
                }
            }
        } catch (IllegalAccessException ex) {
            log.error("Could not set publishStatus on {}", info.dataSourceClass().getSimpleName(), ex);
        }

        return ResponseEntity.ok(Map.of("id", id, "status", newStatus));
    }

    /** The publish flag as the field declares it: Byte on most entities, Integer/Short/Boolean on some. */
    static Object asFieldType(Class<?> type, byte value) {
        if (type == Integer.class || type == int.class) return (int) value;
        if (type == Short.class || type == short.class) return (short) value;
        if (type == Long.class || type == long.class) return (long) value;
        if (type == Boolean.class || type == boolean.class) return value != 0;
        return value;
    }

    /**
     * Executes entity persistence via the generic update repository.
     */
    public ID saveDataAll(ListingInfo<T> info,
                            Map<String, Object> data,
                            Map<String, Object> langData,
                            Map<String, Object> siteData,
                            Map<String, Object> platformData,
                            ID id) {
        if (siteAccessGuard != null) {
            if (id != null && !canAccess(findEntity(info, id))) {
                throw new AccessDeniedException("You cannot edit records of this site");
            }
            if (data != null && !siteAccessGuard.canAccessSite(SiteAccessGuard.siteIdOf(data))) {
                throw new AccessDeniedException("You cannot save records to this site");
            }
        }
        Map<String, Object> oldValues = (cmsEvents != null && id != null)
                ? org.hashtagcms.admin.events.CmsEvents.snapshot(findEntity(info, id)) : null;
        ID savedId = (id != null)
                ? genericUpdateRepository.saveDataAll(info.dataSourceClass(), data, langData, siteData, platformData, id)
                : genericUpdateRepository.saveDataAll(info.dataSourceClass(), data, langData, siteData, platformData);
        if (auditLogger != null) {
            Map<String, Object> query = new LinkedHashMap<>();
            query.put("table", info.dataSourceClass().getSimpleName());
            if (id != null) query.put("id", String.valueOf(id));
            Map<String, Object> executed = new LinkedHashMap<>();
            if (data != null) executed.put("data", data);
            if (langData != null) executed.put("langData", langData);
            if (siteData != null) executed.put("siteData", siteData);
            if (platformData != null) executed.put("platformData", platformData);
            auditLogger.log(id != null ? "update" : "insert", info.moduleName(), query, executed,
                    savedId != null ? savedId : id, userOperations != null ? userOperations.getUserId() : null);
        }
        if (cmsEvents != null) {
            Map<String, Object> eventData = new LinkedHashMap<>();
            if (data != null) eventData.putAll(data);
            if (langData != null && !langData.isEmpty()) eventData.put("lang", langData);
            cmsEvents.admin(id != null ? org.hashtagcms.core.event.CmsDataChanged.UPDATED
                            : org.hashtagcms.core.event.CmsDataChanged.CREATED,
                    info.moduleName(), savedId != null ? savedId : id, eventData,
                    org.hashtagcms.admin.events.CmsEvents.changedBefore(oldValues, data), info.dataSource());
        }
        return savedId != null ? savedId : id;
    }

    /**
     * The record for the edit form, or null when it does not exist or belongs to a site the
     * current user may not manage.
     */
    public Object getEditData(ListingInfo<T> info, ID id) {
        Object record = loadEditData(info, id);
        return canAccess(record) ? record : null;
    }

    @SuppressWarnings("unchecked")
    private Object loadEditData(ListingInfo<T> info, ID id) {
        if (id == null) return null;
        if (info.dataSource() != null) {
            try {
                ReadQueryBuilder<T> builder = info.dataSource().read();
                if (info.dataWith() != null && !info.dataWith().isEmpty()) {
                    builder.with(info.dataWith());
                }
                // PHP getById uses withoutGlobalScopes() on the record itself; related
                // rows (e.g. the current language) keep their scopes.
                builder.withoutGlobalScopes().whereKey(id);
                List<Map<String, Object>> rows = builder.get();
                if (rows != null && !rows.isEmpty()) {
                    return enrichRow(rows.get(0), info);
                }
            } catch (Exception ex) {
                log.warn("Failed to load edit data via dataSource for module {}: {}", info.moduleName(), ex.getMessage());
            }
        }
        return findEntity(info, id);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> enrichRow(Map<String, Object> original, ListingInfo<T> info) {
        if (original == null) return null;
        Map<String, Object> row = new LinkedHashMap<>();

        // 1. Copy all entries and generate dual casing (snake_case <-> camelCase)
        for (Map.Entry<String, Object> entry : original.entrySet()) {
            String key = entry.getKey();
            Object val = entry.getValue();
            row.put(key, val);

            if (key.contains("_")) {
                String camel = snakeToCamel(key);
                row.putIfAbsent(camel, val);
                // Also uppercase first letter for special cases like ZIndex
                if (!camel.isEmpty()) {
                    String capitalizedCamel = Character.toUpperCase(camel.charAt(0)) + camel.substring(1);
                    row.putIfAbsent(capitalizedCamel, val);
                }
            } else {
                String snake = camelToSnake(key);
                row.putIfAbsent(snake, val);
            }
        }

        // 2. Normalize and enrich relation maps
        // Also synthesize relation objects from foreign keys ending in _id
        for (Map.Entry<String, Object> entry : new ArrayList<>(row.entrySet())) {
            String key = entry.getKey();
            Object val = entry.getValue();

            if (key.endsWith("_id") && val != null && !key.equals("parent_id")) {
                String relName = key.substring(0, key.length() - 3);
                Object existingRel = row.get(relName);
                if (existingRel instanceof Map<?, ?> existingMap) {
                    Map<String, Object> relMap = new LinkedHashMap<>((Map<String, Object>) existingMap);
                    enrichNestedMap(relMap);
                    if (relMap.get("id") == null) {
                        relMap.put("id", val);
                    }
                    row.put(relName, relMap);
                } else if (existingRel == null) {
                    Map<String, Object> relMap = new LinkedHashMap<>();
                    relMap.put("id", val);
                    relMap.put(key, val);
                    row.put(relName, relMap);
                }
            } else if (val instanceof Map<?, ?> nestedMap) {
                Map<String, Object> relMap = new LinkedHashMap<>((Map<String, Object>) nestedMap);
                enrichNestedMap(relMap);
                row.put(key, relMap);
            }
        }

        // 3. Ensure 'id' and 'Id' are present
        Object idVal = row.get("id");
        if (idVal == null) idVal = row.get("Id");
        if (idVal != null) {
            row.put("id", idVal);
            row.put("Id", idVal);
        }

        // 4. Ensure 'lang' is not null (put empty map so template expressions like data.lang.name do not crash)
        if (!row.containsKey("lang") || row.get("lang") == null) {
            row.put("lang", new HashMap<String, Object>());
        }

        return row;
    }

    private void enrichNestedMap(Map<String, Object> nested) {
        for (Map.Entry<String, Object> entry : new ArrayList<>(nested.entrySet())) {
            String k = entry.getKey();
            Object v = entry.getValue();
            if (k.contains("_")) {
                nested.putIfAbsent(snakeToCamel(k), v);
            } else {
                nested.putIfAbsent(camelToSnake(k), v);
            }
            if (k.endsWith("_id") && nested.get("id") == null) {
                nested.put("id", v);
            }
        }
        if (nested.get("id") == null && nested.get("Id") != null) {
            nested.put("id", nested.get("Id"));
        }
    }

    private String snakeToCamel(String s) {
        if (s == null || !s.contains("_")) return s;
        StringBuilder sb = new StringBuilder();
        boolean nextUpper = false;
        for (char c : s.toCharArray()) {
            if (c == '_') {
                nextUpper = true;
            } else if (nextUpper) {
                sb.append(Character.toUpperCase(c));
                nextUpper = false;
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private String camelToSnake(String s) {
        if (s == null) return null;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isUpperCase(c)) {
                if (i > 0) sb.append('_');
                sb.append(Character.toLowerCase(c));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    @SuppressWarnings("unchecked")
    public T findEntity(ListingInfo<T> info, ID id) {
        if (id == null) return null;
        return em.find(info.dataSourceClass(), id);
    }

    private Field findField(Class<?> clazz, String fieldName) {
        Class<?> current = clazz;
        while (current != null && current != Object.class) {
            try {
                return current.getDeclaredField(fieldName);
            } catch (NoSuchFieldException ignored) {
                current = current.getSuperclass();
            }
        }
        return null;
    }

    private String capitalize(String s) {
        if (s == null || s.isEmpty()) return s;
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
