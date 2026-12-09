package org.hashtagcms.core.event;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Fired after a CMS record is created, updated, deleted, published, unpublished or sorted, once the change is
 * committed. Listen with a normal Spring {@code @EventListener} (add {@code @Async} to run in the background):
 *
 * <pre>{@code
 * @EventListener(condition = "#e.is('page', 'published')")
 * void onPublish(CmsDataChanged e) { ... }
 * }</pre>
 *
 * <p>The same event, with the same fields, exists in HashtagCMS PHP ({@code HashtagCms\Events\CmsDataChanged}), and
 * configured webhooks receive {@link #toPayload()} as JSON. Hidden columns (passwords, tokens) are never included.</p>
 *
 * @param action     {@code created}, {@code updated}, {@code deleted}, {@code published}, {@code unpublished} or
 *                   {@code sorted}
 * @param resource   the admin module, e.g. {@code city}
 * @param id         the record's id, or null for a sort
 * @param data       the saved values (null on delete)
 * @param before     the old values: on update only the fields that changed, on delete the whole record
 * @param user       who made the change ({@code id}, {@code name}), or null for the system
 * @param siteId     the record's site, when it has one
 * @param source     {@code admin}, {@code api}, {@code cli} or {@code system}
 * @param occurredAt when, UTC
 */
public record CmsDataChanged(String action, String resource, Object id, Map<String, Object> data,
                             Map<String, Object> before, Map<String, Object> user, Long siteId, String source,
                             Instant occurredAt) {

    public static final String CREATED = "created";
    public static final String UPDATED = "updated";
    public static final String DELETED = "deleted";
    public static final String PUBLISHED = "published";
    public static final String UNPUBLISHED = "unpublished";
    public static final String SORTED = "sorted";

    /** The event name webhooks carry. */
    public static final String NAME = "cms.data.changed";

    public CmsDataChanged {
        occurredAt = occurredAt == null ? Instant.now().truncatedTo(ChronoUnit.SECONDS) : occurredAt;
        source = source == null ? "admin" : source;
        data = data == null ? null : Collections.unmodifiableMap(new LinkedHashMap<>(data));
        before = before == null ? null : Collections.unmodifiableMap(new LinkedHashMap<>(before));
    }

    /** Whether this is the given resource (any when null or "*") and one of the given actions (any when none). */
    public boolean is(String resource, String... actions) {
        if (resource != null && !"*".equals(resource) && !resource.equalsIgnoreCase(this.resource)) return false;
        if (actions == null || actions.length == 0) return true;
        for (String a : actions) {
            if (a != null && ("*".equals(a) || a.equalsIgnoreCase(action))) return true;
        }
        return false;
    }

    /** The JSON shape shared with PHP and sent to webhooks. */
    public Map<String, Object> toPayload() {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("event", NAME);
        p.put("action", action);
        p.put("resource", resource);
        p.put("id", id);
        p.put("data", data);
        p.put("before", before);
        p.put("user", user);
        p.put("site_id", siteId);
        p.put("source", source);
        p.put("occurred_at", occurredAt.toString());
        return p;
    }
}
