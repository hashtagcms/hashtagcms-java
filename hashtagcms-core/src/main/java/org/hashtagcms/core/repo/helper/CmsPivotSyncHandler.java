package org.hashtagcms.core.repo.helper;

import org.hashtagcms.support.config.Constants;
import org.hashtagcms.core.dto.ManyToManyRshipMeta;
import org.hashtagcms.core.dto.RshipMeta;
import org.hashtagcms.core.dto.SimpleRshipMeta;
import org.hashtagcms.core.model.PlatformSite;
import org.hashtagcms.core.model.SiteLang;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Handles CMS-specific multi-tenant pivot table synchronization (langs, sites, platforms).
 * Decoupled from GenericUpdateRepository to keep the generic write path clean and domain-agnostic.
 */
@Slf4j
@Component
public class CmsPivotSyncHandler {

    @Autowired
    private EntityManager em;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private SqlQueryBuilder sqlQueryBuilder;

    @Autowired
    private NamedParameterJdbcTemplate namedParameterJdbcTemplate;

    public void syncCmsPivots(Class<?> clazz, Object id,
                              Map<String, Object> langData,
                              Map<String, Object> siteData,
                              Map<String, Object> platformData,
                              Map<String, RshipMeta> rshipMetaMap,
                              boolean changeAllLangs,
                              boolean isInsert) {

        List<SiteLang> supportedSiteLangs = new ArrayList<>();
        Long siteId = resolveSiteId(siteData, platformData);

        if (langData != null) {
            supportedSiteLangs = getLangsRelatedToSite(siteId);
        }

        handleLangs(clazz, rshipMetaMap, supportedSiteLangs, langData, id, changeAllLangs, isInsert);
        handleSite(clazz, rshipMetaMap, siteData, id, siteId, isInsert);
        handlePlatform(clazz, rshipMetaMap, platformData, id, siteId, isInsert);
    }

    private Long resolveSiteId(Map<String, Object> siteData, Map<String, Object> platformData) {
        if (siteData != null && siteData.containsKey("site_id") && siteData.get("site_id") != null) {
            return ((Number) siteData.get("site_id")).longValue();
        }
        if (platformData != null && platformData.containsKey("site_id") && platformData.get("site_id") != null) {
            return ((Number) platformData.get("site_id")).longValue();
        }
        try {
            RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
            if (attrs instanceof ServletRequestAttributes sAttrs) {
                HttpServletRequest req = sAttrs.getRequest();
                HttpSession session = req.getSession(false);
                if (session != null) {
                    Object sSite = session.getAttribute("admin_site_id");
                    if (sSite instanceof Number n) {
                        return n.longValue();
                    } else if (sSite != null && !sSite.toString().isBlank()) {
                        return Long.valueOf(sSite.toString().trim());
                    }
                }
                String pSite = req.getParameter("site_id");
                if (pSite != null && !pSite.isBlank()) {
                    return Long.valueOf(pSite.trim());
                }
            }
        } catch (Exception ignored) {}
        return Constants.DEFAULT_SITE_ID;
    }

    private Long resolveLangId(Map<String, Object> langData) {
        if (langData != null) {
            Object lId = langData.get("lang_id");
            if (lId instanceof Number n) {
                return n.longValue();
            } else if (lId != null && !lId.toString().isBlank()) {
                try {
                    return Long.valueOf(lId.toString().trim());
                } catch (NumberFormatException ignored) {}
            }
        }
        try {
            RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
            if (attrs instanceof ServletRequestAttributes sAttrs) {
                HttpServletRequest req = sAttrs.getRequest();
                HttpSession session = req.getSession(false);
                if (session != null) {
                    Object sLang = session.getAttribute("lang_id");
                    if (sLang == null) {
                        sLang = session.getAttribute("admin_language_id");
                    }
                    if (sLang instanceof Number n) {
                        return n.longValue();
                    } else if (sLang != null && !sLang.toString().isBlank()) {
                        return Long.valueOf(sLang.toString().trim());
                    }
                }
                String pLang = req.getParameter("lang_id");
                if (pLang != null && !pLang.isBlank()) {
                    return Long.valueOf(pLang.trim());
                }
            }
        } catch (Exception ignored) {}

        if (langData != null) {
            Object lId = langData.get("id");
            if (lId instanceof Number n) {
                return n.longValue();
            } else if (lId != null && !lId.toString().isBlank()) {
                try {
                    return Long.valueOf(lId.toString().trim());
                } catch (NumberFormatException ignored) {}
            }
        }
        return Constants.DEFAULT_LANG_ID;
    }

    public void handleSite(Class<?> clazz, Map<String, RshipMeta> rshipMetaMap,
                           Map<String, Object> siteData, Object id, Long siteId, boolean isInsert) {
        if (siteData == null) return;

        isRelationshipPresent(rshipMetaMap, clazz, "sites");
        String tableName = resolveTableName(rshipMetaMap.get("sites"));
        String relatedColumnName = camelToSnake(clazz.getSimpleName()) + "_id";

        Map<String, Object> row = new HashMap<>(siteData);
        row.put("site_id", siteId);
        row.put(relatedColumnName, id);

        if (isInsert) {
            insertRaw(tableName, row);
        } else {
            List<Map<String, Object>> site = getRows(tableName,
                    Map.of("site_id", siteId, relatedColumnName, id));
            if (!site.isEmpty()) {
                updateRaw(tableName, row, List.of("site_id", relatedColumnName));
            }
        }
    }

    public void handleLangs(Class<?> clazz, Map<String, RshipMeta> rshipMetaMap,
                            List<SiteLang> supportedSiteLangs, Map<String, Object> langData,
                            Object id, boolean changeAllLangs, boolean isInsert) {
        if (langData == null) return;

        isRelationshipPresent(rshipMetaMap, clazz, "langs");
        SimpleRshipMeta rshipMeta = (SimpleRshipMeta) rshipMetaMap.get("langs");
        String relatedColumnName = camelToSnake(clazz.getSimpleName()) + "_id";
        java.sql.Timestamp date = new java.sql.Timestamp(System.currentTimeMillis());

        if (isInsert) {
            List<Map<String, Object>> rows = new ArrayList<>();
            if (supportedSiteLangs != null && !supportedSiteLangs.isEmpty()) {
                for (SiteLang siteLang : supportedSiteLangs) {
                    Long langId = siteLang.getSiteLangId().getLangId();
                    Map<String, Object> row = new HashMap<>(langData);
                    row.remove("id");
                    row.put("lang_id", langId);
                    row.put(relatedColumnName, id);
                    row.put(Constants.UPDATED_AT, date);
                    row.put(Constants.CREATED_AT, date);
                    rows.add(row);
                }
            } else {
                Long langId = resolveLangId(langData);
                Map<String, Object> row = new HashMap<>(langData);
                row.remove("id");
                row.put("lang_id", langId);
                row.put(relatedColumnName, id);
                row.put(Constants.UPDATED_AT, date);
                row.put(Constants.CREATED_AT, date);
                rows.add(row);
            }
            insertRawBatch(rshipMeta.getOtherTable(), rows);
        } else {
            if (!changeAllLangs) {
                Long langId = resolveLangId(langData);
                Map<String, Object> criteria = new HashMap<>();
                criteria.put("lang_id", langId);
                criteria.put(relatedColumnName, id);
                List<Map<String, Object>> existing = getRows(rshipMeta.getOtherTable(), criteria);

                Map<String, Object> row = new HashMap<>(langData);
                row.remove("id");
                row.put("lang_id", langId);
                row.put(relatedColumnName, id);
                row.put(Constants.UPDATED_AT, date);

                if (!existing.isEmpty()) {
                    updateRaw(rshipMeta.getOtherTable(), row, List.of("lang_id", relatedColumnName));
                } else {
                    row.put(Constants.CREATED_AT, date);
                    insertRaw(rshipMeta.getOtherTable(), row);
                }
            } else {
                List<Map<String, Object>> langs = getRows(rshipMeta.getOtherTable(),
                        Map.of(relatedColumnName, id));
                for (Map<String, Object> langEntity : langs) {
                    Long langId = ((Number) langEntity.get("lang_id")).longValue();
                    Map<String, Object> row = new HashMap<>(langData);
                    row.remove("id");
                    row.put("lang_id", langId);
                    row.put(relatedColumnName, id);
                    row.put(Constants.UPDATED_AT, date);
                    updateRaw(rshipMeta.getOtherTable(), row, List.of("lang_id", relatedColumnName));
                }
            }
        }
    }

    public void handlePlatform(Class<?> clazz, Map<String, RshipMeta> rshipMetaMap,
                               Map<String, Object> platformData, Object id, Long siteId, boolean isInsert) {
        if (platformData == null) return;

        isRelationshipPresent(rshipMetaMap, clazz, "platforms");
        String tableName = resolveTableName(rshipMetaMap.get("platforms"));
        String relatedColumnName = clazz.getSimpleName().toLowerCase() + "_id";

        if (isInsert) {
            Map<String, Object> row = new HashMap<>(platformData);
            row.put(relatedColumnName, id);
            for (PlatformSite platformSite : getPlatformRelatedToSite(siteId)) {
                row.put("platform_id", platformSite.getPlatformSiteId().getPlatformId());
                insertRaw(tableName, row);
            }
        } else {
            if (!platformData.containsKey("platform_id")) {
                throw new IllegalArgumentException(
                        String.format("platform_id not sent for save: %s", clazz.getSimpleName()));
            }
            Long platformId = ((Number) platformData.get("platform_id")).longValue();
            List<Map<String, Object>> platform = getRows(tableName,
                    Map.of("platform_id", platformId, relatedColumnName, id));
            if (!platform.isEmpty()) {
                Map<String, Object> row = new HashMap<>(platformData);
                row.put(relatedColumnName, id);
                updateRaw(tableName, row, List.of("platform_id", relatedColumnName));
            }
        }
    }

    public List<SiteLang> getLangsRelatedToSite(Long siteId) {
        return em.createQuery(
                        "SELECT s FROM SiteLang s WHERE s.siteLangId.siteId = :siteId AND deletedAt IS NULL",
                        SiteLang.class)
                .setParameter("siteId", siteId)
                .getResultList();
    }

    public List<PlatformSite> getPlatformRelatedToSite(Long siteId) {
        return em.createQuery(
                        "SELECT s FROM PlatformSite s WHERE s.siteLangId.siteId = :siteId",
                        PlatformSite.class)
                .setParameter("siteId", siteId)
                .getResultList();
    }

    // ─── Raw JDBC helpers ────────────────────────────────────────────────────────

    public void insertRawBatch(String tableName, List<Map<String, Object>> rows) {
        if (rows.isEmpty()) return;
        rows.forEach(this::sanitizeRow);
        new SimpleJdbcInsert(jdbcTemplate).withTableName(tableName)
                .executeBatch(rows.toArray(new Map[0]));
    }

    public void insertRaw(String tableName, Map<String, Object> row) {
        if (row.isEmpty()) return;
        sanitizeRow(row);
        new SimpleJdbcInsert(jdbcTemplate).withTableName(tableName).execute(row);
    }

    public int updateRaw(String tableName, Map<String, Object> row, List<String> keyColumns) {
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

    public void sanitizeRow(Map<String, Object> row) {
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

    public List<Map<String, Object>> getRows(String tableName, Map<String, Object> criteria) {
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

    private String resolveTableName(RshipMeta rshipMeta) {
        if (rshipMeta instanceof SimpleRshipMeta s) return s.getOtherTable();
        if (rshipMeta instanceof ManyToManyRshipMeta m) return m.getJoinTable();
        throw new IllegalArgumentException("Unknown RshipMeta type: " + (rshipMeta != null ? rshipMeta.getClass() : "null"));
    }

    private void isRelationshipPresent(Map<String, RshipMeta> rshipMetaMap,
                                       Class<?> clazz, String name) {
        if (rshipMetaMap == null || !rshipMetaMap.containsKey(name)) {
            throw new RuntimeException(String.format(
                    "'%s' relationship not declared in %s", name, clazz.getSimpleName()));
        }
    }

    private static String camelToSnake(String name) {
        if (name == null) return null;
        StringBuilder sb = new StringBuilder(name.length() + 4);
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (Character.isUpperCase(c)) {
                if (i > 0) {
                    sb.append('_');
                }
                sb.append(Character.toLowerCase(c));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
