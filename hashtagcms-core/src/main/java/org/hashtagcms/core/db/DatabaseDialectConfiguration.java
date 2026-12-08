package org.hashtagcms.core.db;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanPostProcessor;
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
}
