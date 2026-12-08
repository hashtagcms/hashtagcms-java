package org.hashtagcms.support.util;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Resolves {@code {{env.<key>}}} placeholders inside stored string values against
 * the current runtime {@link Environment} (application properties, OS environment
 * variables, {@code -D} system properties, active-profile config, …).
 *
 * <p>This lets a CMS value that differs per environment — typically a URL in
 * {@code site_props}, {@code module_props} or a module's {@code data_handler} —
 * be stored <b>once</b> as a placeholder instead of a full, environment-specific
 * URL. For example a {@code module_props} value of
 * {@code {{env.services.catalog.url}}/products} resolves to
 * {@code https://catalog.dev.internal/products} in dev and
 * {@code https://catalog.example.com/products} in prod, driven purely by the
 * property {@code services.catalog.url} in each environment.</p>
 *
 * <h2>Syntax</h2>
 * <ul>
 *   <li>{@code {{env.KEY}}} — replaced with the value of property {@code KEY}.
 *       {@code KEY} may contain dots (e.g. {@code app.cdn.base-url}).</li>
 *   <li>{@code {{env.KEY|fallback}}} — uses {@code fallback} when {@code KEY} is
 *       not set. The {@code |} separator is used (not {@code :}) so fallback URLs
 *       containing {@code ://} are not misparsed.</li>
 * </ul>
 *
 * <p>When a key is unset and no fallback is given, the placeholder is left intact
 * (and a warning logged once per key) so the problem is visible rather than
 * silently producing a broken/empty URL. Values without {@code {{env.}} are
 * returned unchanged with negligible cost.</p>
 *
 * <h2>Secrets are never resolved</h2>
 * <p>Resolved values reach public responses ({@code site_props} in site configs, module props in load-data),
 * and anyone who can edit those values could otherwise read any property. So a key that names a secret
 * (password, secret, token, credential, private, key, ...) or a connection setting
 * ({@code spring.datasource.*}, {@code htcms.datasources.*}, {@code spring.mail.*}, ...) is refused and
 * treated as unset: its fallback is used, or the token is left as it is. Setting
 * {@code htcms.placeholders.allowed-prefixes} (comma separated, for example {@code services.,cdn.})
 * limits placeholders further to keys that start with one of those prefixes.</p>
 */
@Slf4j
@Component
public class PlaceholderResolver {

    /** Cheap guard so the common (no-placeholder) case skips regex work entirely. */
    private static final String MARKER = "{{env.";

    /**
     * Matches {@code {{env.KEY}}} or {@code {{env.KEY|fallback}}}. The token is
     * intentionally strict (no spaces inside the braces) so it stays selective and
     * does not clash with other {@code {{…}}} templating that may appear in content.
     */
    private static final Pattern PATTERN =
            Pattern.compile("\\{\\{env\\.([A-Za-z0-9_.\\-]+)(?:\\|([^}]*))?\\}\\}");

    /** Words that mark a key as secret, matched against the key's lower-case parts (split on . _ -). */
    private static final java.util.Set<String> SECRET_WORDS = java.util.Set.of(
            "password", "passwd", "pwd", "pass", "secret", "secrets", "token", "credential", "credentials",
            "private", "key", "keys", "apikey", "privatekey", "accesskey", "secretkey", "signature", "salt", "jwt",
            "username", "user", "auth", "authorization", "cookie", "session", "dsn");

    /** Key prefixes that hold connection settings (URLs with credentials, hosts, users). */
    private static final java.util.List<String> SECRET_PREFIXES = java.util.List.of(
            "spring.datasource", "htcms.datasources", "spring.r2dbc", "spring.flyway", "spring.liquibase",
            "spring.mail", "spring.data.redis", "spring.redis", "spring.security", "spring.cloud", "htcms.security",
            "htcms.api.internal", "htcms.installer", "htcms.log", "htcms.jobs", "htcms.mail", "htcms.storage");

    /** Optional property: comma-separated key prefixes; when set, only keys under one of them resolve. */
    public static final String ALLOWED_PREFIXES_PROPERTY = "htcms.placeholders.allowed-prefixes";

    private final Environment environment;

    public PlaceholderResolver(final Environment environment) {
        this.environment = environment;
    }

    /**
     * Resolves every {@code {{env.KEY}}} placeholder in {@code value}.
     *
     * @param value the raw stored value (may be {@code null}).
     * @return the value with placeholders replaced; {@code null} in, {@code null} out.
     */
    public String resolve(final String value) {
        if (value == null || value.isEmpty() || !value.contains(MARKER)) {
            return value;
        }
        Matcher matcher = PATTERN.matcher(value);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String key = matcher.group(1);
            String fallback = matcher.group(2);
            boolean allowed = isAllowedKey(key);
            if (!allowed) {
                log.warn("Placeholder {{env.{}}} refused: the key names a secret or connection setting, or is "
                        + "outside {}.", key, ALLOWED_PREFIXES_PROPERTY);
            }
            String resolved = allowed ? environment.getProperty(key) : null;
            if (resolved == null) {
                if (fallback != null) {
                    resolved = fallback;
                } else if (!allowed) {
                    resolved = matcher.group(0);
                } else {
                    // Leave the placeholder intact so the misconfiguration is diagnosable.
                    log.warn("Unresolved placeholder {{env.{}}} — no property '{}' in the current environment "
                            + "and no |fallback given; leaving the token as-is.", key, key);
                    resolved = matcher.group(0);
                }
            }
            matcher.appendReplacement(out, Matcher.quoteReplacement(resolved));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    /** False for a key that names a secret or connection setting, or that is outside the allowed prefixes. */
    public boolean isAllowedKey(final String key) {
        if (key == null || key.isBlank()) {
            return false;
        }
        String normalized = key.toLowerCase(Locale.ROOT).replace('_', '.').replace('-', '.');
        for (String prefix : SECRET_PREFIXES) {
            if (normalized.equals(prefix) || normalized.startsWith(prefix + ".")) {
                return false;
            }
        }
        for (String part : normalized.split("\\.")) {
            if (SECRET_WORDS.contains(part) || part.endsWith("password") || part.endsWith("secret")
                    || part.endsWith("token") || part.endsWith("key")) {
                return false;
            }
        }
        String allowed = environment.getProperty(ALLOWED_PREFIXES_PROPERTY);
        if (allowed == null || allowed.isBlank()) {
            return true;
        }
        String lower = key.toLowerCase(Locale.ROOT);
        for (String prefix : allowed.split(",")) {
            String p = prefix.trim().toLowerCase(Locale.ROOT);
            if (!p.isEmpty() && lower.startsWith(p)) {
                return true;
            }
        }
        return false;
    }
}
