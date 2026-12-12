package org.hashtagcms.app.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.beans.factory.support.BeanDefinitionRegistryPostProcessor;
import org.springframework.context.EnvironmentAware;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.FileTemplateResolver;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/**
 * Dev profile only ({@code ./htcms dev}): every module's {@code src/main/resources/templates} folder becomes a
 * template source, ahead of the classpath, with caching off. An edited template shows on the next page load,
 * with no build and no restart. A template that is not in a source folder still comes from the classpath.
 */
@Configuration(proxyBeanMethods = false)
@Profile("dev")
public class DevSourceTemplatesConfiguration {

    private static final Logger log = LoggerFactory.getLogger(DevSourceTemplatesConfiguration.class);

    @Bean
    static BeanDefinitionRegistryPostProcessor htcmsDevSourceTemplateResolvers() {
        return new Registrar();
    }

    static final class Registrar implements BeanDefinitionRegistryPostProcessor, EnvironmentAware {
        private Environment environment;

        @Override
        public void setEnvironment(Environment environment) {
            this.environment = environment;
        }

        @Override
        public void postProcessBeanDefinitionRegistry(BeanDefinitionRegistry registry) {
            Path root = Path.of(environment.getProperty("htcms.dev.source-root", ".")).toAbsolutePath().normalize();
            try (Stream<Path> modules = Files.list(root)) {
                int[] order = {1};
                modules.map(m -> m.resolve("src/main/resources/templates"))
                        .filter(Files::isDirectory)
                        .sorted()
                        .forEach(dir -> {
                            BeanDefinition def = BeanDefinitionBuilder.genericBeanDefinition(FileTemplateResolver.class, () -> resolver(dir, order[0]))
                                    .getBeanDefinition();
                            registry.registerBeanDefinition("htcmsDevTemplates" + order[0], def);
                            log.info("[dev] templates are read from {}", dir);
                            order[0]++;
                        });
            } catch (Exception e) {
                log.warn("[dev] could not list the modules in {}: {}", root, e.getMessage());
            }
        }

        private static FileTemplateResolver resolver(Path dir, int order) {
            FileTemplateResolver r = new FileTemplateResolver();
            r.setPrefix(dir.toString() + File.separator);
            r.setSuffix(".html");
            r.setTemplateMode(TemplateMode.HTML);
            r.setCharacterEncoding(StandardCharsets.UTF_8.name());
            r.setCacheable(false);
            r.setCheckExistence(true);
            r.setOrder(order);
            return r;
        }
    }
}
