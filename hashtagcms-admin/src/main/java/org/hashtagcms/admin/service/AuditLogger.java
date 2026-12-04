package org.hashtagcms.admin.service;

import lombok.extern.slf4j.Slf4j;
import org.hashtagcms.core.model.CMSModules;
import org.hashtagcms.core.repo.jparepos.CMSModulesRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

/**
 * Admin audit trail in the {@code logs} table — the Java counterpart of PHP
 * {@code QueryLogger}. Every admin insert, update, delete and publish is recorded with the
 * site, module, user, action and the data involved; the admin "Logs" module lists them.
 *
 * <p>{@code query} holds what was changed (table, where/id), {@code executed_query} the
 * submitted data, both as JSON. Turn it off with {@code htcms.admin.query-logging=false}.
 * {@link #startBuffering()} / {@link #commitLogs()} batch the entries of a bulk operation
 * on the current thread. Never throws: an audit failure must not undo the admin change.</p>
 */
@Slf4j
@Service
public class AuditLogger {

    private static final String INSERT = "INSERT INTO logs (site_id, user_id, module_id, record_id, action_performed, "
            + "query, executed_query, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
    private static final int MAX_ACTION = 60;

    private final JdbcTemplate jdbc;
    private final ObjectProvider<CMSModulesRepository> modules;
    private final ObjectProvider<ViewRenderer> viewRenderer;
    private final ObjectMapper mapper = new ObjectMapper();
    private final ThreadLocal<List<Object[]>> buffer = new ThreadLocal<>();

    @Value("${htcms.admin.query-logging:true}")
    private volatile boolean enabled = true;

    public AuditLogger(JdbcTemplate jdbc, ObjectProvider<CMSModulesRepository> modules,
                       ObjectProvider<ViewRenderer> viewRenderer) {
        this.jdbc = jdbc;
        this.modules = modules;
        this.viewRenderer = viewRenderer;
    }

    /**
     * Records one admin action. {@code moduleName} is the admin controller name
     * (e.g. {@code country}); {@code userId} may be null for unauthenticated contexts, in
     * which case nothing is written (the column is NOT NULL, as in PHP).
     */
    public void log(String action, String moduleName, Object query, Object executedQuery, Object recordId, Long userId) {
        if (!enabled || userId == null) return;
        try {
            Timestamp now = new Timestamp(System.currentTimeMillis());
            Object[] row = {
                    siteId(), userId, moduleId(moduleName), recordId(recordId),
                    truncate(action == null ? "" : action), json(query), json(executedQuery), now, now};
            List<Object[]> buf = buffer.get();
            if (buf != null) {
                buf.add(row);
            } else {
                jdbc.update(INSERT, row);
            }
        } catch (Exception e) {
            log.warn("Audit log write failed ({} on {}): {}", action, moduleName, e.getMessage());
        }
    }

    /** Start collecting this thread's entries instead of writing each one. */
    public void startBuffering() {
        if (buffer.get() == null) buffer.set(new ArrayList<>());
    }

    /** Write every buffered entry in one batch and stop buffering. */
    public boolean commitLogs() {
        List<Object[]> buf = buffer.get();
        buffer.remove();
        if (buf == null || buf.isEmpty()) return false;
        try {
            jdbc.batchUpdate(INSERT, buf);
            return true;
        } catch (Exception e) {
            log.warn("Audit log batch write failed ({} entries): {}", buf.size(), e.getMessage());
            return false;
        }
    }

    public void enableLogging() {
        enabled = true;
    }

    public void disableLogging() {
        enabled = false;
    }

    public boolean isEnabled() {
        return enabled;
    }

    private Long siteId() {
        try {
            ViewRenderer vr = viewRenderer.getIfAvailable();
            return vr != null ? vr.getActiveAdminSiteId() : 1L;
        } catch (Exception e) {
            return 1L;
        }
    }

    private Long moduleId(String moduleName) {
        if (moduleName == null) return null;
        try {
            CMSModulesRepository repo = modules.getIfAvailable();
            CMSModules m = repo != null ? repo.findByControllerName(moduleName) : null;
            return m != null ? m.getId() : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static Long recordId(Object id) {
        if (id instanceof Number n) return n.longValue();
        if (id == null) return 0L;
        try {
            return Long.parseLong(id.toString().trim());
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    /** Keys never written to the audit table (a user save carries the new password). */
    private static final java.util.Set<String> REDACT = java.util.Set.of(
            "password", "password_confirmation", "remember_token", "token", "secret",
            "api_key", "api_secret", "access_token", "refresh_token", "authorization");

    static Object redact(Object value) {
        if (value instanceof java.util.Map<?, ?> map) {
            java.util.Map<String, Object> out = new java.util.LinkedHashMap<>();
            map.forEach((k, v) -> {
                String key = String.valueOf(k);
                out.put(key, REDACT.contains(key.toLowerCase(java.util.Locale.ROOT)) ? "[REDACTED]" : redact(v));
            });
            return out;
        }
        if (value instanceof java.util.Collection<?> c) {
            List<Object> out = new ArrayList<>();
            for (Object o : c) out.add(redact(o));
            return out;
        }
        return value;
    }

    private String json(Object value) {
        if (value == null) return null;
        if (value instanceof String s) return s;
        try {
            return mapper.writeValueAsString(redact(value));
        } catch (Exception e) {
            return String.valueOf(value);
        }
    }

    private static String truncate(String s) {
        return s.length() > MAX_ACTION ? s.substring(0, MAX_ACTION) : s;
    }
}
