package org.hashtagcms.core.security;

import org.hashtagcms.api.spi.FrontendDataMode;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * The form login against the database users. The rest of the security setup (filter chain, password encoder) is in
 * {@code org.hashtagcms.support.security.WebSecurityConfig}, which needs no database.
 */
@Configuration
public class DatabaseLoginConfig {

    /**
     * Not in {@code api} mode, where the frontend registers its own provider that signs in through the API.
     * {@link ConditionalOnMissingBean}, so a host app's own provider wins.
     */
    @Bean
    @ConditionalOnMissingBean(AuthenticationProvider.class)
    @Conditional(FrontendDataMode.Database.class)
    public AuthenticationProvider authenticationProvider(CustomUserDetailsService userDetailsService,
                                                         PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return provider;
    }
}
