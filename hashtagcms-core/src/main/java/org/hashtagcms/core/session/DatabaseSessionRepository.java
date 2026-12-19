package org.hashtagcms.core.session;

import org.hashtagcms.support.security.CmsPrincipal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.serializer.DefaultDeserializer;
import org.springframework.core.serializer.DefaultSerializer;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.session.SessionRepository;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Keeps sessions in PHP's {@code sessions} table ({@code id}, {@code user_id}, {@code ip_address},
 * {@code user_agent}, {@code payload}, {@code last_activity}), so every server of an install sees the same session.
 * Used unless {@code htcms.session.store=memory}.
 *
 * <p>The payload is the session's attributes, Java-serialised and base64-encoded (PHP keeps its own serialised
 * payload the same way, so the two editions can't read each other's sessions; nobody needs them to).
 * {@code last_activity} is in seconds, as in PHP.</p>
 *
 * <p>A request writes the row only when the session is new, its id changed, or its attributes serialise to
 * something different; otherwise it only moves {@code last_activity} forward, and only when the stored value is
 * at least {@link #TOUCH_INTERVAL} old. An attribute that can't be serialised is left out of the row (it stays
 * in this server's request only) and logged once per name.</p>
 *
 * <p>The table is {@code sessions} unless another is named ({@code htcms.session.table}), for an app that keeps its
 * sessions apart from PHP's; it must have the same columns. The name must be a plain identifier.</p>
 *
 * <p>Before the CMS is installed there is no {@code sessions} table yet: the web installer's sessions are then kept
 * in this server's memory, and each one moves into the table on its first save once the table exists, so an
 * install in progress keeps its session.</p>
 */
public class DatabaseSessionRepository implements SessionRepository<DatabaseSession> {

    private static final Logger log = LoggerFactory.getLogger(DatabaseSessionRepository.class);

    /** How stale {@code last_activity} may get before a request that changed nothing still updates it. */
    static final Duration TOUCH_INTERVAL = Duration.ofSeconds(60);

    /** Payload keys for the session's own data, next to the attributes. */
    private static final String KEY_ATTRIBUTES = "attributes";
    private static final String KEY_CREATED = "created";
    private static final String KEY_MAX_INACTIVE = "maxInactiveSeconds";

    /** The default table, PHP's. */
    public static final String DEFAULT_TABLE = "sessions";

    private static final java.util.regex.Pattern PLAIN_IDENTIFIER =
            java.util.regex.Pattern.compile("[A-Za-z_][A-Za-z0-9_]{0,62}");

    private final JdbcTemplate jdbc;
    private final String table;
    private final Duration defaultMaxInactive;
    private final DefaultSerializer serializer = new DefaultSerializer();
    private final DefaultDeserializer deserializer;
    private final Set<String> reportedUnserialisable = ConcurrentHashMap.newKeySet();

    /** How long a "no sessions table yet" answer is trusted before looking again. */
    static final Duration TABLE_RECHECK = Duration.ofSeconds(2);

    /** Sessions kept in memory while the table doesn't exist (before install). */
    private final Map<String, DatabaseSession> beforeInstall = new ConcurrentHashMap<>();
    private volatile boolean tableReady;
    private volatile long tableCheckedAt;

    public DatabaseSessionRepository(JdbcTemplate jdbc, Duration defaultMaxInactive, ClassLoader classLoader) {
        this(jdbc, defaultMaxInactive, classLoader, DEFAULT_TABLE);
    }

    /**
     * @param table the sessions table, a plain identifier (letters, digits, underscore; not starting with a digit)
     * @throws IllegalArgumentException when {@code table} is anything else
     */
    public DatabaseSessionRepository(JdbcTemplate jdbc, Duration defaultMaxInactive, ClassLoader classLoader,
                                     String table) {
        if (table == null || !PLAIN_IDENTIFIER.matcher(table).matches()) {
            throw new IllegalArgumentException("htcms.session.table must be a plain table name (letters, digits and _,"
                    + " not starting with a digit), got: " + table);
        }
        this.table = table;
        this.jdbc = jdbc;
        this.defaultMaxInactive = defaultMaxInactive;
        this.deserializer = new DefaultDeserializer(classLoader);
    }

    /** The table sessions are kept in. */
    public String table() {
        return table;
    }

    @Override
    public DatabaseSession createSession() {
        return new DatabaseSession(defaultMaxInactive);
    }

    /** True once the {@code sessions} table exists (checked at most every {@link #TABLE_RECHECK} until then). */
    boolean tableReady() {
        if (tableReady) {
            return true;
        }
        long now = System.nanoTime();
        if (tableCheckedAt != 0 && now - tableCheckedAt < TABLE_RECHECK.toNanos()) {
            return false;
        }
        tableCheckedAt = now;
        try {
            jdbc.queryForList("SELECT id FROM " + table + " WHERE 1 = 0");
            tableReady = true;
        } catch (org.springframework.dao.DataAccessException e) {
            tableReady = false;
        }
        return tableReady;
    }

    @Override
    public void save(DatabaseSession session) {
        if (!tableReady()) {
            if (session.storedId() != null && !session.storedId().equals(session.getId())) {
                beforeInstall.remove(session.storedId());
            }
            beforeInstall.put(session.getId(), session);
            return;
        }
        if (!beforeInstall.isEmpty()) {
            if (session.storedId() != null) {
                beforeInstall.remove(session.storedId());
            }
            if (beforeInstall.remove(session.getId()) != null) {
                // Kept in memory before the table existed: written as a new row now.
                session.markUnsaved();
            }
        }
        String payload = encode(session);
        long lastActivity = session.getLastAccessedTime().getEpochSecond();
        boolean moved = session.storedId() != null && !session.storedId().equals(session.getId());
        if (moved) {
            jdbc.update("UPDATE " + table + " SET id = ? WHERE id = ?", session.getId(), session.storedId());
        }
        if (session.storedId() == null || moved || !payload.equals(session.storedPayload())) {
            RequestInfo info = RequestInfo.current();
            int updated = jdbc.update("UPDATE " + table + " SET user_id = ?, ip_address = ?, user_agent = ?, payload = ?,"
                            + " last_activity = ? WHERE id = ?",
                    userId(session), info.ipAddress(), info.userAgent(), payload, lastActivity, session.getId());
            if (updated == 0) {
                jdbc.update("INSERT INTO " + table + " (id, user_id, ip_address, user_agent, payload, last_activity)"
                                + " VALUES (?, ?, ?, ?, ?, ?)",
                        session.getId(), userId(session), info.ipAddress(), info.userAgent(), payload, lastActivity);
            }
            session.markSaved(payload, lastActivity);
        } else if (lastActivity - session.storedLastActivity() >= TOUCH_INTERVAL.toSeconds()) {
            jdbc.update("UPDATE " + table + " SET last_activity = ? WHERE id = ?", lastActivity, session.getId());
            session.markSaved(payload, lastActivity);
        }
    }

    @Override
    public DatabaseSession findById(String id) {
        if (id == null || id.isBlank() || id.length() > 255) {
            return null;
        }
        DatabaseSession inMemory = beforeInstall.get(id);
        if (inMemory != null) {
            if (inMemory.isExpired()) {
                beforeInstall.remove(id);
                return null;
            }
            return inMemory;
        }
        if (!tableReady()) {
            return null;
        }
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT payload, last_activity FROM " + table + " WHERE id = ?", id);
        if (rows.isEmpty()) {
            return null;
        }
        Object rawPayload = rows.get(0).get("payload");
        String payload = rawPayload == null ? "" : rawPayload.toString();
        long lastActivity = ((Number) rows.get(0).get("last_activity")).longValue();
        DatabaseSession session;
        try {
            session = decode(id, payload, lastActivity);
        } catch (Exception e) {
            // A payload this server can't read (another app's row, a class that no longer exists): start afresh.
            log.warn("Session {}...: could not read its stored data ({}); the visitor gets a new session.",
                    id.substring(0, Math.min(6, id.length())), e.getMessage());
            deleteById(id);
            return null;
        }
        if (session.isExpired()) {
            deleteById(id);
            return null;
        }
        return session;
    }

    @Override
    public void deleteById(String id) {
        beforeInstall.remove(id);
        if (!tableReady()) {
            return;
        }
        jdbc.update("DELETE FROM " + table + " WHERE id = ?", id);
    }

    /** Ends every session of this user except {@code keepId} (log out other devices); returns how many. */
    public int deleteOtherSessionsOf(Long userId, String keepId) {
        if (userId == null) {
            return 0;
        }
        beforeInstall.entrySet().removeIf(e -> !e.getKey().equals(keepId) && userId.equals(userId(e.getValue())));
        if (!tableReady()) {
            return 0;
        }
        return jdbc.update("DELETE FROM " + table + " WHERE user_id = ? AND id <> ?", userId, keepId == null ? "" : keepId);
    }

    /** Deletes the sessions idle for longer than the default timeout; returns how many. */
    public int deleteExpired(Instant now) {
        beforeInstall.values().removeIf(s -> s.isExpired(now));
        if (!tableReady()) {
            return 0;
        }
        long cutoff = now.minus(defaultMaxInactive).getEpochSecond();
        return jdbc.update("DELETE FROM " + table + " WHERE last_activity < ?", cutoff);
    }

    private Long userId(DatabaseSession session) {
        Object context = session.getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        if (context instanceof SecurityContext securityContext) {
            Authentication auth = securityContext.getAuthentication();
            if (auth != null && auth.getPrincipal() instanceof CmsPrincipal principal) {
                return principal.getUserId();
            }
        }
        return null;
    }

    String encode(DatabaseSession session) {
        Map<String, Object> attributes = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : session.attributes().entrySet()) {
            if (serialisable(e.getKey(), e.getValue())) {
                attributes.put(e.getKey(), e.getValue());
            }
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put(KEY_CREATED, session.getCreationTime().toEpochMilli());
        data.put(KEY_MAX_INACTIVE, session.getMaxInactiveInterval().toSeconds());
        data.put(KEY_ATTRIBUTES, attributes);
        return Base64.getEncoder().encodeToString(serialise(data));
    }

    @SuppressWarnings("unchecked")
    private DatabaseSession decode(String id, String payload, long lastActivity) throws IOException {
        Map<String, Object> data = (Map<String, Object>) deserializer.deserialize(
                new ByteArrayInputStream(Base64.getDecoder().decode(payload)));
        Map<String, Object> attributes = (Map<String, Object>) data.getOrDefault(KEY_ATTRIBUTES, Map.of());
        Instant created = Instant.ofEpochMilli(((Number) data.get(KEY_CREATED)).longValue());
        Duration maxInactive = Duration.ofSeconds(((Number) data.get(KEY_MAX_INACTIVE)).longValue());
        return new DatabaseSession(id, attributes, created, Instant.ofEpochSecond(lastActivity), maxInactive,
                payload, lastActivity);
    }

    private boolean serialisable(String name, Object value) {
        try {
            serialise(value);
            return true;
        } catch (RuntimeException e) {
            if (reportedUnserialisable.add(name)) {
                log.warn("Session attribute '{}' ({}) can't be serialised, so it is not saved to the sessions table:"
                                + " it is lost when the next request goes to another server. Store a Serializable"
                                + " value instead. ({})",
                        name, value == null ? "null" : value.getClass().getName(), e.getMessage());
            }
            return false;
        }
    }

    private byte[] serialise(Object value) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream(512);
            serializer.serialize(value, out);
            return out.toByteArray();
        } catch (IOException | IllegalArgumentException e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
    }
}
