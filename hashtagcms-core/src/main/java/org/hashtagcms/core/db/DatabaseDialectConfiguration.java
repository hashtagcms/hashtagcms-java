package org.hashtagcms.core.db;

import com.zaxxer.hikari.HikariDataSource;
import org.flywaydb.core.api.Location;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.flyway.autoconfigure.FlywayConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

/**
 * Detects the database behind the application's data source and publishes its
 * {@link SqlDialect}, both as a bean and through {@link SqlDialect#current()}.
 */
@Configuration(proxyBeanMethods = false)
public class DatabaseDialectConfiguration {

    /**
     * With a {@code jdbc:sqlite:} URL, the pool opens its connections through
     * {@link SqliteDataSource}, which sets SQLite up as HashtagCMS needs it.
     */
    @Bean
    static BeanPostProcessor hashtagCmsSqliteDataSource() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessBeforeInitialization(Object bean, String beanName) {
                if (bean instanceof HikariDataSource hikari && hikari.getDataSource() == null
                        && hikari.getJdbcUrl() != null && hikari.getJdbcUrl().startsWith("jdbc:sqlite:")) {
                    hikari.setDataSource(new SqliteDataSource(hikari.getJdbcUrl()));
                }
                return bean;
            }
        };
    }

    @Bean
    public SqlDialect sqlDialect(ObjectProvider<DataSource> dataSource) {
        SqlDialect dialect = SqlDialect.of(dataSource.getIfAvailable());
        SqlDialect.setCurrent(dialect);
        return dialect;
    }

    /**
     * Spring Boot's own Flyway run ({@code spring.flyway.enabled=true}) reads
     * {@code classpath:db/migration} unless told otherwise. HashtagCMS keeps one folder per
     * database ({@code db/migration/mysql}, {@code db/migration/postgresql}), so the default
     * location is pointed at the folder for the connected database. Locations an
     * application sets itself are left as they are.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(FlywayConfigurationCustomizer.class)
    static class FlywayLocations {
        @Bean
        FlywayConfigurationCustomizer hashtagCmsFlywayLocations() {
            return configuration -> {
                Location[] locations = configuration.getLocations();
                boolean isDefault = locations.length == 1
                        && locations[0].isClassPath()
                        && "db/migration".equals(locations[0].getPath());
                if (isDefault) {
                    configuration.locations(SqlDialect.of(configuration.getDataSource()).migrationLocation());
                }
            };
        }
    }
}
