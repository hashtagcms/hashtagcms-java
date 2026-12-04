package org.hashtagcms.app.cli;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnNotWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.ConversionService;
import org.springframework.format.support.DefaultFormattingConversionService;

/**
 * CLI-mode (non-web) wiring. When the app runs as {@code ./htcms cms:*} the servlet
 * stack is absent, so beans that Spring MVC would normally provide are supplied here.
 * Notably a {@link ConversionService} (MVC contributes {@code mvcConversionService}
 * in web mode) that core repository helpers depend on.
 */
@Configuration
@ConditionalOnNotWebApplication
public class CliConfig {

    @Bean
    @ConditionalOnMissingBean(ConversionService.class)
    public ConversionService conversionService() {
        return new DefaultFormattingConversionService();
    }
}
