package org.hashtagcms.api.keygenerators.strategies;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Supplier;

/**
 * The request parameters a page can depend on: the data_key_map keys of every UrlService module (the only module type
 * that reads the visitor's input, as in PHP). Only these go into the load-data cache key, so {@code ?utm=1} or junk
 * parameters share the page's entry instead of filling the cache with copies. Read again a minute after the last
 * read, or at once after any admin change.
 */
@Slf4j
public class UrlServiceParamKeys implements Supplier<Set<String>> {

    private static final long REFRESH_MS = 60_000;

    private final ObjectProvider<JdbcTemplate> jdbc;
    private volatile Set<String> keys;
    private volatile long loadedAt;

    public UrlServiceParamKeys(ObjectProvider<JdbcTemplate> jdbc) {
        this.jdbc = jdbc;
    }

    /** The keys, or null when they can't be read (then every parameter counts, which is always correct). */
    @Override
    public Set<String> get() {
        long now = System.currentTimeMillis();
        if (keys == null || now - loadedAt > REFRESH_MS) {
            keys = load();
            loadedAt = now;
        }
        return keys;
    }

    @org.springframework.context.event.EventListener(org.hashtagcms.core.event.CmsDataChanged.class)
    public void forget() {
        loadedAt = 0;
    }

    private Set<String> load() {
        JdbcTemplate template = jdbc.getIfAvailable();
        if (template == null) {
            return null;
        }
        try {
            Set<String> out = new HashSet<>();
            template.queryForList("select data_key_map from modules where data_type = 'UrlService' and deleted_at is null",
                    String.class).forEach(map -> {
                if (map != null) {
                    Arrays.stream(map.split(",")).map(String::trim).filter(k -> !k.isEmpty()).forEach(out::add);
                }
            });
            return Set.copyOf(out);
        } catch (RuntimeException e) {
            log.debug("UrlService keys not read: {}", e.getMessage());
            return null;
        }
    }
}
