package org.hashtagcms.admin.security;

import org.hashtagcms.support.security.CsrfProtectionMatcher;
import org.hashtagcms.support.security.HashtagCmsSecurityFilterChain;
import org.hashtagcms.support.security.LoginFailureHandler;
import org.hashtagcms.support.security.CmsRememberMeServices;
import org.hashtagcms.support.security.CmsUserDetailsService;
import org.hashtagcms.support.security.RememberMeKey;
import org.hashtagcms.support.security.RememberMeStamp;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;

/**
 * The admin panel's own security chain, for {@code <htcms.admin.prefix>/**} only. It is registered whatever the host
 * application does: a host that defines its own {@code SecurityFilterChain} switches off HashtagCMS's default chain,
 * but not this one, so the admin is never left open. A host replaces it by declaring a bean named
 * {@code htcmsAdminSecurityFilterChain}.
 *
 * <ul>
 *   <li>Every admin page needs a signed-in user; a guest is sent to {@code <prefix>/login}.</li>
 *   <li>{@code <prefix>/login} and {@code <prefix>/password/**} (forgot and reset) are open.</li>
 *   <li>Sign-in is staff only ({@link AdminLoginSuccessHandler}); remember-me uses the same key and cookie as the
 *       website, so in the bundle one sign-in covers both.</li>
 *   <li>{@code <prefix>/logout} signs out and returns to the admin login page.</li>
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
public class AdminSecurityConfiguration {

    public static final String BEAN_NAME = "htcmsAdminSecurityFilterChain";

    @Value("${htcms.admin.prefix:/admin}")
    private String adminPrefix;

    @Value("${htcms.api.route-prefix:api/hashtagcms}")
    private String apiPrefix;

    @Value("${htcms.security.remember-me-key:${REMEMBER_ME_KEY:}}")
    private String rememberMeKey;

    @Bean(name = BEAN_NAME)
    @Order(Ordered.HIGHEST_PRECEDENCE + 10)
    @ConditionalOnMissingBean(name = BEAN_NAME)
    public HashtagCmsSecurityFilterChain htcmsAdminSecurityFilterChain(
            HttpSecurity http, ObjectProvider<UserDetailsService> userDetailsServices,
            ObjectProvider<RememberMeStamp> rememberMeStamps) throws Exception {
        final String prefix = normalizePrefix(adminPrefix);
        final String loginPage = prefix + "/login";
        http.securityMatcher(prefix, prefix + "/**")
                .csrf(csrf -> csrf.requireCsrfProtectionMatcher(new CsrfProtectionMatcher(prefix, apiPrefix)))
                .authorizeHttpRequests(r -> r
                        .requestMatchers(loginPage, prefix + "/password/**").permitAll()
                        .anyRequest().authenticated())
                // The admin UI polls <prefix>/heartbeat to detect an expired session and expects a bare 401 there.
                .exceptionHandling(ex -> ex
                        .defaultAuthenticationEntryPointFor(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
                                request -> {
                                    String uri = request.getRequestURI();
                                    return uri != null && uri.endsWith(prefix + "/heartbeat");
                                })
                        .defaultAuthenticationEntryPointFor(new LoginUrlAuthenticationEntryPoint(loginPage),
                                request -> true))
                .formLogin(form -> form
                        .loginPage(loginPage)
                        .loginProcessingUrl(loginPage)
                        .usernameParameter("email")
                        .passwordParameter("password")
                        .successHandler(new AdminLoginSuccessHandler(prefix))
                        .failureHandler(new LoginFailureHandler(loginPage))
                        .permitAll())
                .logout(logout -> logout
                        .logoutUrl(prefix + "/logout")
                        .logoutSuccessUrl(loginPage + "?logout")
                        .invalidateHttpSession(true)
                        .deleteCookies("JSESSIONID", "remember-me")
                        .permitAll());
        // The library's own store first: an app with a sign-in of its own has a second UserDetailsService.
        UserDetailsService users = CmsUserDetailsService.pick(userDetailsServices);
        if (users != null) {
            // Same key, parameter and cookie as the website's chain, so the cookie works in both.
            String key = RememberMeKey.resolve(rememberMeKey);
            http.rememberMe(rm -> rm
                    .key(key)
                    .rememberMeServices(new CmsRememberMeServices(key, users, rememberMeStamps.getIfAvailable())));
        }
        return new HashtagCmsSecurityFilterChain(http.build());
    }

    /** {@code admin}, {@code /admin/} → {@code /admin}. */
    static String normalizePrefix(String prefix) {
        if (prefix == null || prefix.isBlank()) {
            return "/admin";
        }
        String s = prefix.trim();
        if (!s.startsWith("/")) {
            s = "/" + s;
        }
        while (s.length() > 1 && s.endsWith("/")) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }
}
