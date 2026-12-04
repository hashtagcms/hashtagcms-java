package org.hashtagcms.core.config;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.util.Map;

/**
 * Adds low-precedence defaults that HashtagCMS relies on. Every value here can be overridden
 * by the host application's own configuration.
 * <ul>
 *   <li>{@code spring.jackson.use-jackson2-defaults=true}: Spring Boot 4 uses Jackson 3, whose
 *       defaults differ from Jackson 2 (for example, a {@code null} for a primitive field now
 *       fails, and properties are sorted). HashtagCMS JSON (API responses and native-query row
 *       mapping) is built for the Jackson 2 behaviour, as in the PHP edition.</li>
 *   <li>On PostgreSQL, {@code stringtype=unspecified} is added to the JDBC URL unless the URL
 *       sets {@code stringtype} itself. HashtagCMS binds some values (dates, numbers from
 *       forms) as strings, which MySQL converts on its own; with this setting PostgreSQL
 *       does the same instead of rejecting a varchar for a timestamp or bigint column.
 *       Turn it off with {@code htcms.db.postgres-untyped-strings=false}.</li>
 * </ul>
 */
public class HashtagCmsDefaultsEnvironmentPostProcessor implements EnvironmentPostProcessor {

    static final String SOURCE_NAME = "hashtagcmsDefaults";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (environment.getPropertySources().contains(SOURCE_NAME)) {
            return;
        }
        environment.getPropertySources().addLast(new MapPropertySource(SOURCE_NAME,
                Map.of("spring.jackson.use-jackson2-defaults", "true")));

        String url = environment.getProperty("spring.datasource.url");
        String tuned = withUntypedStrings(url);
        if (!tuned.equals(url == null ? "" : url)
                && environment.getProperty("htcms.db.postgres-untyped-strings", Boolean.class, true)) {
            environment.getPropertySources().addFirst(new MapPropertySource(SOURCE_NAME + "Datasource",
                    Map.of("spring.datasource.url", tuned)));
        }
    }

    /** Adds {@code stringtype=unspecified} to a PostgreSQL JDBC URL that does not set it. */
    static String withUntypedStrings(String url) {
        if (url == null) {
            return "";
        }
        if (!url.startsWith("jdbc:postgresql:") || url.contains("stringtype=")) {
            return url;
        }
        return url + (url.contains("?") ? "&" : "?") + "stringtype=unspecified";
    }
}
