package org.hashtagcms.core.session;

import org.springframework.session.Session;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * One visitor's session, as kept in the {@code sessions} table by {@link DatabaseSessionRepository}. It remembers the
 * id it was loaded with, so a changed id (sign-in protection against session fixation) moves the row instead of
 * leaving the old one behind, and the payload it was loaded with, so a request that changed nothing writes nothing.
 */
final class DatabaseSession implements Session {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final char[] ID_CHARS =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789".toCharArray();

    /** Session ids are 40 characters, like Laravel's. */
    static final int ID_LENGTH = 40;

    private String id;
    private String storedId;
    private final Map<String, Object> attributes;
    private final Instant creationTime;
    private Instant lastAccessedTime;
    private Duration maxInactiveInterval;

    /** The payload and last activity as they are in the table (null for a new session). */
    private String storedPayload;
    private long storedLastActivity;

    /** A new session. */
    DatabaseSession(Duration maxInactiveInterval) {
        this.id = newId();
        this.storedId = null;
        this.attributes = new LinkedHashMap<>();
        this.creationTime = Instant.now();
        this.lastAccessedTime = this.creationTime;
        this.maxInactiveInterval = maxInactiveInterval;
        this.storedPayload = null;
        this.storedLastActivity = 0;
    }

    /** A session read from the table. */
    DatabaseSession(String id, Map<String, Object> attributes, Instant creationTime, Instant lastAccessedTime,
                    Duration maxInactiveInterval, String storedPayload, long storedLastActivity) {
        this.id = id;
        this.storedId = id;
        this.attributes = new LinkedHashMap<>(attributes);
        this.creationTime = creationTime;
        this.lastAccessedTime = lastAccessedTime;
        this.maxInactiveInterval = maxInactiveInterval;
        this.storedPayload = storedPayload;
        this.storedLastActivity = storedLastActivity;
    }

    static String newId() {
        char[] id = new char[ID_LENGTH];
        for (int i = 0; i < id.length; i++) {
            id[i] = ID_CHARS[RANDOM.nextInt(ID_CHARS.length)];
        }
        return new String(id);
    }

    @Override
    public String getId() {
        return id;
    }

    @Override
    public String changeSessionId() {
        this.id = newId();
        return this.id;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getAttribute(String name) {
        return (T) attributes.get(name);
    }

    @Override
    public Set<String> getAttributeNames() {
        return Set.copyOf(attributes.keySet());
    }

    @Override
    public void setAttribute(String name, Object value) {
        if (value == null) {
            removeAttribute(name);
        } else {
            attributes.put(name, value);
        }
    }

    @Override
    public void removeAttribute(String name) {
        attributes.remove(name);
    }

    @Override
    public Instant getCreationTime() {
        return creationTime;
    }

    @Override
    public void setLastAccessedTime(Instant lastAccessedTime) {
        this.lastAccessedTime = lastAccessedTime;
    }

    @Override
    public Instant getLastAccessedTime() {
        return lastAccessedTime;
    }

    @Override
    public void setMaxInactiveInterval(Duration interval) {
        this.maxInactiveInterval = interval;
    }

    @Override
    public Duration getMaxInactiveInterval() {
        return maxInactiveInterval;
    }

    @Override
    public boolean isExpired() {
        return isExpired(Instant.now());
    }

    boolean isExpired(Instant now) {
        if (maxInactiveInterval.isNegative()) {
            return false;
        }
        return !now.isBefore(lastAccessedTime.plus(maxInactiveInterval));
    }

    Map<String, Object> attributes() {
        return attributes;
    }

    /** The id the row has in the table, or null when the session was never saved. */
    String storedId() {
        return storedId;
    }

    String storedPayload() {
        return storedPayload;
    }

    long storedLastActivity() {
        return storedLastActivity;
    }

    /** Treats the session as never saved, so the next save inserts its row. */
    void markUnsaved() {
        this.storedId = null;
        this.storedPayload = null;
        this.storedLastActivity = 0;
    }

    /** Records what is now in the table, so a second save in the same request writes only what changed since. */
    void markSaved(String payload, long lastActivity) {
        this.storedId = this.id;
        this.storedPayload = payload;
        this.storedLastActivity = lastActivity;
    }
}
