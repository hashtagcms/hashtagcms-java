package org.hashtagcms.admin.events;

import lombok.extern.slf4j.Slf4j;
import org.hashtagcms.admin.baseoperations.UserOperations;
import org.hashtagcms.core.event.CmsDataChanged;
import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.time.temporal.TemporalAccessor;
import java.util.Collection;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Fires {@link CmsDataChanged} for admin saves, deletes, publishes and sorts. The event goes out after the
 * transaction commits (right away when there is none), so a listener never sees a change that was rolled back, and
 * a failing listener is logged without breaking the save.
 */
@Slf4j
@Service
public class CmsEvents {

    /** Never sent in an event, whatever the module's hidden list says. */
    static final Set<String> ALWAYS_HIDDEN = Set.of("password", "remember_token", "api_token", "secret", "token",
            "two_factor_secret", "two_factor_recovery_codes");

    private final ApplicationEventPublisher publisher;
    private final ObjectProvider<UserOperations> userOperations;

    public CmsEvents(ApplicationEventPublisher publisher, ObjectProvider<UserOperations> userOperations) {
        this.publisher = publisher;
        this.userOperations = userOperations;
    }

    /** Fires the event after commit. */
    public void fire(CmsDataChanged event) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    publishNow(event);
                }
            });
        } else {
            publishNow(event);
        }
    }

    /** An admin change by the signed-in user. Hidden columns of {@code wrapper} are left out of data and before. */
    public void admin(String action, String resource, Object id, Map<String, Object> data, Map<String, Object> before,
                      EloquentWrapper<?> wrapper) {
        Map<String, Object> cleanData = clean(data, wrapper);
        Map<String, Object> cleanBefore = clean(before, wrapper);
        fire(new CmsDataChanged(action, resource, id, cleanData, cleanBefore, currentUser(),
                siteIdOf(cleanData != null ? cleanData : cleanBefore), "admin", null));
    }

    private void publishNow(CmsDataChanged event) {
        try {
            publisher.publishEvent(event);
        } catch (RuntimeException e) {
            log.warn("A CmsDataChanged listener failed for {} {} {}: {}", event.resource(), event.action(), event.id(),
                    e.getMessage(), e);
        }
    }

    private Map<String, Object> currentUser() {
        UserOperations ops = userOperations.getIfAvailable();
        if (ops == null) return null;
        try {
            return ops.currentUser().map(u -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", u.getUserId());
                m.put("name", u.getDisplayName());
                return m;
            }).orElse(null);
        } catch (RuntimeException e) {
            return null; // no request or no security context
        }
    }

    // Snapshots ---------------------------------------------------------------------------------------------

    /** The entity's simple column values with snake_case keys (relations and collections left out). */
    public static Map<String, Object> snapshot(Object entity) {
        if (entity == null) return null;
        Map<String, Object> out = new LinkedHashMap<>();
        for (Class<?> c = entity.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || Modifier.isTransient(f.getModifiers())) continue;
                if (!isSimple(f.getType())) continue;
                try {
                    f.setAccessible(true);
                    out.putIfAbsent(snake(f.getName()), plain(f.get(entity)));
                } catch (IllegalAccessException | RuntimeException ignored) {
                    // inaccessible field: skip
                }
            }
        }
        return out;
    }

    /** The old values of the fields this save changes (keys as posted), or null when none changed. */
    public static Map<String, Object> changedBefore(Map<String, Object> oldValues, Map<String, Object> newValues) {
        if (oldValues == null || newValues == null) return null;
        Map<String, Object> out = new LinkedHashMap<>();
        newValues.forEach((key, value) -> {
            String k = snake(key);
            if (!oldValues.containsKey(k)) return;
            Object old = oldValues.get(k);
            if (!sameValue(old, value)) out.put(k, old);
        });
        return out.isEmpty() ? null : out;
    }

    static boolean sameValue(Object a, Object b) {
        if (a == null || b == null) return a == null && (b == null || String.valueOf(b).isEmpty());
        if (a instanceof Number na && !(b instanceof Collection<?>)) {
            try {
                return new BigDecimal(na.toString()).compareTo(new BigDecimal(String.valueOf(b).trim())) == 0;
            } catch (NumberFormatException e) {
                return false;
            }
        }
        if (a instanceof Boolean ba) {
            String s = String.valueOf(b).trim();
            return ba == ("1".equals(s) || "true".equalsIgnoreCase(s));
        }
        return Objects.equals(String.valueOf(a), String.valueOf(b));
    }

    private static Map<String, Object> clean(Map<String, Object> values, EloquentWrapper<?> wrapper) {
        if (values == null) return null;
        Map<String, Object> out = new LinkedHashMap<>();
        values.forEach((k, v) -> {
            if (k == null) return;
            String key = k.toLowerCase(Locale.ROOT);
            if (key.startsWith("_") || ALWAYS_HIDDEN.contains(key) || key.contains("password")) return;
            if (wrapper != null && wrapper.isHidden(key)) return;
            out.put(k, plain(v));
        });
        return out;
    }

    static Long siteIdOf(Map<String, Object> values) {
        if (values == null) return null;
        Object v = values.get("site_id");
        if (v == null) v = values.get("siteId");
        if (v == null) return null;
        try {
            return Long.valueOf(String.valueOf(v).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static boolean isSimple(Class<?> t) {
        return t.isPrimitive() || Number.class.isAssignableFrom(t) || CharSequence.class.isAssignableFrom(t)
                || t == Boolean.class || t == Character.class || t.isEnum() || Date.class.isAssignableFrom(t)
                || TemporalAccessor.class.isAssignableFrom(t);
    }

    private static Object plain(Object v) {
        if (v == null || v instanceof Number || v instanceof Boolean || v instanceof String) return v;
        if (v instanceof Date d) return d.toInstant().toString();
        if (v instanceof Collection<?> c) return c.stream().map(CmsEvents::plain).toList();
        if (v instanceof Object[] a) return java.util.Arrays.stream(a).map(CmsEvents::plain).toList();
        if (v instanceof Map<?, ?> m) {
            Map<String, Object> out = new LinkedHashMap<>();
            m.forEach((k, val) -> out.put(String.valueOf(k), plain(val)));
            return out;
        }
        if (v instanceof Enum<?> e) return e.name();
        return String.valueOf(v);
    }

    static String snake(String name) {
        if (name == null) return null;
        return name.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
    }
}
