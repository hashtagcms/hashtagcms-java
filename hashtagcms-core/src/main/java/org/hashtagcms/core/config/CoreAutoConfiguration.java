package org.hashtagcms.core.config;

import org.hashtagcms.support.config.SupportAutoConfiguration;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationPackages;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.ImportBeanDefinitionRegistrar;
import org.springframework.core.type.AnnotationMetadata;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * Auto-configuration for the HashtagCMS core library: entities, repositories,
 * the Eloquent query layer and the database login. The database-free helpers
 * (security, HTTP client, resilience) come from {@link SupportAutoConfiguration}. Adding
 * {@code hashtagcms-core} (directly or transitively) to a Spring Boot app wires
 * all of this without any {@code @ComponentScan}/{@code @EntityScan} in the app.
 *
 * <p>Rather than declaring static {@code @EnableJpaRepositories}/{@code @EntityScan}
 * (which would override Spring Boot's scanning of the host application's own entities
 * and repositories), it registers the library's packages into
 * {@link AutoConfigurationPackages}. Spring Boot's JPA auto-configuration then discovers
 * both HashtagCMS entities/repositories and the host application's entities/repositories
 * additively.</p>
 */
@AutoConfiguration(after = SupportAutoConfiguration.class)
@ComponentScan(
        basePackages = "org.hashtagcms.core",
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = CoreAutoConfiguration.class))
@EnableJpaAuditing
@Import(CoreAutoConfiguration.LibraryPackageRegistrar.class)
public class CoreAutoConfiguration {

    static class LibraryPackageRegistrar implements ImportBeanDefinitionRegistrar {
        @Override
        public void registerBeanDefinitions(AnnotationMetadata metadata, BeanDefinitionRegistry registry) {
            AutoConfigurationPackages.register(registry, "org.hashtagcms.core.model");
            AutoConfigurationPackages.register(registry, "org.hashtagcms.core.repo");
        }
    }
}
