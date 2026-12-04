package org.hashtagcms.api.menuloaders;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration class for menu loading functionality.
 * This class provides a default implementation of the {@link MenuLoader} interface
 * when no other implementation is available in the application context.
 *
 * To define your own strategy you can implement MenuLoader interface.
 */
@Configuration
public class MenuConfig {

    /**
     * Provides a default implementation of the {@link MenuLoader} interface.
     * This bean is only registered if no other {@link MenuLoader} bean exists.
     *
     * @return A new instance of {@link DefaultMenuLoader}
     */
    @Bean
    @ConditionalOnMissingBean(MenuLoader.class)
    public MenuLoader menuLoader() {
        return new DefaultMenuLoader();
    }
}