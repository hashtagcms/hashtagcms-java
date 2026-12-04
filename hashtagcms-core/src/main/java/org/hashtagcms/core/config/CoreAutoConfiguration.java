package org.hashtagcms.core.config;

import org.hashtagcms.core.httpclient.HttpClientConfig;
import org.hashtagcms.core.httpclient.HttpClientVariables;
import org.hashtagcms.core.resilience4j.Resilience4jConfig;
import org.hashtagcms.core.resilience4j.Resilience4jVariables;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationPackages;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.ImportBeanDefinitionRegistrar;
import org.springframework.core.type.AnnotationMetadata;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * Auto-configuration for the HashtagCMS core library: entities, repositories,
 * the Eloquent query layer, HTTP client and resilience infrastructure. Adding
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
@AutoConfiguration
@ComponentScan(
        basePackages = "org.hashtagcms.core",
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = CoreAutoConfiguration.class))
@EnableJpaAuditing
@EnableCaching
@Import({HttpClientVariables.class, HttpClientConfig.class,
        Resilience4jVariables.class, Resilience4jConfig.class,
        CoreAutoConfiguration.LibraryPackageRegistrar.class})
public class CoreAutoConfiguration {

    static class LibraryPackageRegistrar implements ImportBeanDefinitionRegistrar {
        @Override
        public void registerBeanDefinitions(AnnotationMetadata metadata, BeanDefinitionRegistry registry) {
            AutoConfigurationPackages.register(registry, "org.hashtagcms.core.model");
            AutoConfigurationPackages.register(registry, "org.hashtagcms.core.repo");
        }
    }
}
