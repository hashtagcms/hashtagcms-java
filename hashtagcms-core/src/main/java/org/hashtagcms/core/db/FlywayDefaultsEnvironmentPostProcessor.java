package org.hashtagcms.core.db;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.io.IOException;
import java.util.Map;

/**
 * HashtagCMS brings Flyway for its own tables ({@link CmsMigrations}), which also switches on Spring Boot's Flyway for
 * {@code classpath:db/migration}. An app with no scripts there has nothing for it to run, and on a database that
 * already has tables Spring Boot's Flyway would stop the app ("non-empty schema without schema history table"). So
 * when there are no such scripts, {@code spring.flyway.enabled} defaults to false. The app's own setting always wins.
 */
public class FlywayDefaultsEnvironmentPostProcessor implements EnvironmentPostProcessor {

    static final String SOURCE_NAME = "hashtagcmsFlywayDefaults";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (environment.getPropertySources().contains(SOURCE_NAME) || hasAppMigrations(application)) {
            return;
        }
        environment.getPropertySources().addLast(new MapPropertySource(SOURCE_NAME,
                Map.of("spring.flyway.enabled", "false")));
    }

    public static boolean hasAppMigrations(SpringApplication application) {
        ClassLoader loader = application != null && application.getClassLoader() != null
                ? application.getClassLoader() : FlywayDefaultsEnvironmentPostProcessor.class.getClassLoader();
        try {
            return new PathMatchingResourcePatternResolver(loader)
                    .getResources("classpath*:db/migration/**/*.sql").length > 0;
        } catch (IOException e) {
            return true; // can't tell: leave Spring Boot's default alone
        }
    }
}
