package org.hashtagcms.core.db;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * The extra databases declared under {@code htcms.datasources.<name>}, each opened as a small
 * connection pool the first time a module asks for it and closed when the application stops.
 *
 * <p>{@link #connectionFor(String)} is PHP's {@code ModuleLoader::queryConnection()}: a module's
 * Description names a database only when it is exactly a declared name (spaces around it are
 * ignored). Anything else, a real description included, means the CMS's own database.</p>
 */
@Slf4j
@Component
@EnableConfigurationProperties(NamedDataSourceProperties.class)
public class NamedDataSources implements DisposableBean {

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_\\-]+");

    private final NamedDataSourceProperties properties;
    private final Map<String, HikariDataSource> pools = new ConcurrentHashMap<>();

    public NamedDataSources(NamedDataSourceProperties properties) {
        this.properties = properties;
    }

    /** The declared connection a module's Description names, or empty for the CMS's own database. */
    public Optional<String> connectionFor(String description) {
        if (description == null) {
            return Optional.empty();
        }
        String name = description.trim();
        if (name.isEmpty() || !NAME.matcher(name).matches() || !properties.getDatasources().containsKey(name)) {
            return Optional.empty();
        }
        return Optional.of(name);
    }

    /** The pool for a declared name, opened on first use. */
    public DataSource get(String name) {
        NamedDataSourceProperties.Connection settings = properties.getDatasources().get(name);
        if (settings == null) {
            throw new IllegalArgumentException("No database named '" + name + "' under htcms.datasources");
        }
        return pools.computeIfAbsent(name, n -> open(n, settings));
    }

    private static HikariDataSource open(String name, NamedDataSourceProperties.Connection settings) {
        if (settings.getUrl() == null || settings.getUrl().isBlank()) {
            throw new IllegalStateException("htcms.datasources." + name + ".url is not set");
        }
        HikariConfig config = new HikariConfig();
        config.setPoolName("htcms-" + name);
        config.setJdbcUrl(settings.getUrl());
        config.setUsername(settings.getUsername());
        config.setPassword(settings.getPassword());
        if (settings.getDriverClassName() != null && !settings.getDriverClassName().isBlank()) {
            config.setDriverClassName(settings.getDriverClassName());
        }
        config.setMaximumPoolSize(Math.max(1, settings.getMaximumPoolSize()));
        config.setMinimumIdle(0);
        if (settings.isReadOnly()) {
            if (settings.getUrl().startsWith("jdbc:sqlite:")) {
                // The SQLite driver can't switch an open connection to read-only, so it is opened read-only
                // (SQLITE_OPEN_READONLY); the pool's own setReadOnly(true) then matches and is accepted.
                config.addDataSourceProperty("open_mode", "1");
            } else if (settings.getUrl().startsWith("jdbc:postgresql:")) {
                // The PostgreSQL driver honours read-only only inside transactions unless told otherwise; queries
                // here run in auto-commit.
                config.addDataSourceProperty("readOnlyMode", "always");
            }
            config.setReadOnly(true);
        }
        log.info("[datasources] opening '{}' ({})", name, settings.getUrl().replaceAll("//[^/@]*@", "//***@"));
        return new HikariDataSource(config);
    }

    @Override
    public void destroy() {
        pools.values().forEach(HikariDataSource::close);
        pools.clear();
    }
}
