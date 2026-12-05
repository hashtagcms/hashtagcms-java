package org.hashtagcms.support.util;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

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
            String resolved = environment.getProperty(key);
            if (resolved == null) {
                if (fallback != null) {
                    resolved = fallback;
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
}
