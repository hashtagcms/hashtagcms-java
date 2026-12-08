package org.hashtagcms.core.db;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.jpa.autoconfigure.EntityManagerFactoryDependsOnPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

/**
 * {@code htcms.db.migrate=true} (env {@code HTCMS_DB_MIGRATE}): the app creates and updates the HashtagCMS tables
 * itself when it starts, before JPA opens, with {@link CmsMigrations}. Independent of Spring Boot's
 * {@code spring.flyway.*}, which stays the host application's own. It creates tables only: the CMS data and the first
 * admin come from {@code cms:install}.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "htcms.db.migrate", havingValue = "true")
public class CmsMigrateOnStartup {

    static final String BEAN_NAME = "htcmsSchemaMigrations";

    @Bean(name = BEAN_NAME)
    InitializingBean htcmsSchemaMigrations(DataSource dataSource) {
        return () -> CmsMigrations.flyway(dataSource).migrate();
    }

    /** JPA waits for the migrations. */
    @Bean
    static EntityManagerFactoryDependsOnPostProcessor htcmsSchemaMigrationsBeforeJpa() {
        return new EntityManagerFactoryDependsOnPostProcessor(BEAN_NAME);
    }
}
