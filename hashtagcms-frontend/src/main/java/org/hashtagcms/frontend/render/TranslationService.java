package org.hashtagcms.frontend.render;

import tools.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Frontend i18n — the Java counterpart of Laravel's {@code trans()/__()}. Translations
 * are bundled at {@code classpath*:i18n/<locale>.json} (flat {@code "group.key" → text}
 * maps ported from the PHP {@code resources/lang/<locale>/<group>.php} files). Lookups
 * fall back: requested locale → default locale → the provided fallback → the key itself.
 */
@Slf4j
@Component
public class TranslationService {

    private final ObjectMapper objectMapper;

    @Value("${htcms.frontend.lang:en}")
    private String defaultLocale;

    /** locale -> (group.key -> translation) */
    private final Map<String, Map<String, String>> bundles = new HashMap<>();

    public TranslationService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @PostConstruct
    @SuppressWarnings("unchecked")
    void load() {
        try {
            Resource[] files = new PathMatchingResourcePatternResolver().getResources("classpath*:i18n/*.json");
            for (Resource res : files) {
                String name = res.getFilename();
                if (name == null || !name.endsWith(".json")) continue;
                String locale = name.substring(0, name.length() - 5).toLowerCase();
                try (var in = res.getInputStream()) {
                    Map<String, String> map = objectMapper.readValue(in, Map.class);
                    bundles.merge(locale, map, (a, b) -> { a.putAll(b); return a; });
                }
            }
            log.info("[i18n] loaded {} locale bundle(s): {}", bundles.size(), bundles.keySet());
        } catch (Exception e) {
            log.warn("[i18n] could not load translation bundles: {}", e.getMessage());
        }
    }

    /**
     * Resolve a translation key for a locale. Accepts the PHP-style namespaced key
     * (e.g. {@code hashtagcms::auth.Password}) — the {@code hashtagcms::} prefix is
     * stripped. Returns {@code fallback} (or the bare key) when nothing matches.
     */
    public String translate(String key, String localeIso, String fallback) {
        if (key == null) return fallback;
        String k = key.contains("::") ? key.substring(key.indexOf("::") + 2) : key;
        String locale = (localeIso != null && !localeIso.isBlank()) ? localeIso.toLowerCase() : defaultLocale;

        String v = lookup(locale, k);
        if (v == null && !locale.equals(defaultLocale)) {
            v = lookup(defaultLocale, k);
        }
        if (v != null) return v;
        return fallback != null ? fallback : k;
    }

    private String lookup(String locale, String key) {
        Map<String, String> map = bundles.get(locale);
        return map != null ? map.get(key) : null;
    }

    /** Exposed for tests. */
    Map<String, Map<String, String>> bundles() {
        return Collections.unmodifiableMap(bundles);
    }
}
