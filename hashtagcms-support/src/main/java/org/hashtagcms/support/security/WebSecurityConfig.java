package org.hashtagcms.support.security;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;


/**
 * Sensible default security for the CMS. Every bean here is
 * {@link ConditionalOnMissingBean}, so a consuming application that defines its
 * own {@link SecurityFilterChain} / {@link PasswordEncoder} / authentication beans
 * fully takes over — the shipped defaults never hijack a host app's security.
 */
@Configuration
@EnableWebSecurity
public class WebSecurityConfig {

    /**
     * The local user store (core's database users), when there is one. Remember-me needs it; a frontend-only jar
     * has none.
     */
    @Autowired
    private org.springframework.beans.factory.ObjectProvider<org.springframework.security.core.userdetails.UserDetailsService> userDetailsServices;

    /** Core's per-user remember-me stamp ({@code users.remember_token}), when core is present. */
    @Autowired
    private org.springframework.beans.factory.ObjectProvider<RememberMeStamp> rememberMeStamps;

    /**
     * Admin URL prefix — the security counterpart of the admin module's
     * {@code htcms.admin.prefix} (PHP: {@code cmsInfo.base_path}). Read here so the
     * auth rules follow a customised base path; defaults to {@code /admin} when the
     * admin module (which defines the property) is not on the classpath.
     */
    @org.springframework.beans.factory.annotation.Value("${htcms.admin.prefix:/admin}")
    private String adminPrefix;

    /** API URL prefix ({@code htcms.api.route-prefix}, as PHP route_prefix); its unsafe methods are token-authenticated and CSRF-exempt. */
    @org.springframework.beans.factory.annotation.Value("${htcms.api.route-prefix:api/hashtagcms}")
    private String apiPrefix;

    /**
     * Signs remember-me tokens. Must be set via {@code htcms.security.remember-me-key}
     * (or {@code REMEMBER_ME_KEY}) in production — every HashtagCMS Java install that
     * left this unset used to share the same literal key, so anyone who read this
     * source could forge another install's remember-me cookie. With nothing configured
     * we fall back to a key generated fresh per JVM start (logged once): safe, but it
     * invalidates remember-me cookies across restarts.
     */
    @org.springframework.beans.factory.annotation.Value("${htcms.security.remember-me-key:${REMEMBER_ME_KEY:}}")
    private String rememberMeKey;

    /** The admin panel's address when it runs on another server (env {@code HTCMS_ADMIN_URL}): staff go there after login. */
    @org.springframework.beans.factory.annotation.Value("${htcms.admin.url:}")
    private String adminUrl;

    /** The admin module's own security; present when this app has the admin panel. */
    static final String ADMIN_MODULE_CLASS = "org.hashtagcms.admin.security.AdminSecurityConfiguration";

    private boolean adminInThisApp() {
        return org.springframework.util.ClassUtils.isPresent(ADMIN_MODULE_CLASS, getClass().getClassLoader());
    }

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(WebSecurityConfig.class);

    /** {@code htcms.frontend.data.mode}: in {@code api} mode visitors sign in through the API, so there is no remember-me. */
    @org.springframework.beans.factory.annotation.Value("${" + org.hashtagcms.api.spi.FrontendDataMode.PROPERTY + ":}")
    private String frontendDataMode;

    /** Extra logout steps, such as ending the API token of a frontend in {@code api} mode. */
    @Autowired
    private org.springframework.beans.factory.ObjectProvider<org.springframework.security.web.authentication.logout.LogoutHandler> logoutHandlers;

    private boolean apiMode() {
        return org.hashtagcms.api.spi.FrontendDataMode.of(frontendDataMode) == org.hashtagcms.api.spi.FrontendDataMode.API;
    }

    private String resolveRememberMeKey() {
        return RememberMeKey.resolve(rememberMeKey);
    }

    /**
     * The default chain: the website's login and logout, and the rest of the app. It backs off when the host app
     * defines its own {@link SecurityFilterChain}; HashtagCMS's own path chains (the admin's) don't count.
     */
    @Bean
    @ConditionalOnMissingBean(value = SecurityFilterChain.class, ignored = HashtagCmsSecurityFilterChain.class)
    public SecurityFilterChain securityFilterChain(HttpSecurity httpSecurity) throws Exception {
        final String prefix = normalizePrefix(adminPrefix);
        httpSecurity
                // CSRF stays on for session-cookie-authenticated requests (admin UI, web
                // forms). Exempt only the token-authenticated API's unsafe methods and the
                // pre-auth installer. The few GET endpoints that change state (admin destroy /
                // publish, site and language switch, API cache clearing) need the token too,
                // so an <img> on another site can't trigger them (CsrfProtectionMatcher).
                .csrf(csrf -> csrf.requireCsrfProtectionMatcher(new CsrfProtectionMatcher(prefix, apiPrefix)))
                .authorizeHttpRequests(
                        request -> request
                                // Admin panel requires an authenticated (staff) user;
                                // guests are bounced to /login and returned after sign-in.
                                .requestMatchers(prefix + "/**").authenticated()
                                .anyRequest().permitAll())
                // The admin UI polls <prefix>/heartbeat to detect session expiry. For that
                // XHR the client expects a 401 (not the HTML form-login redirect, which it
                // would otherwise read as a live session), so answer this one path with a
                // bare 401 when unauthenticated. Every other protected path still redirects
                // to /login as before.
                .exceptionHandling(ex -> ex.defaultAuthenticationEntryPointFor(
                        new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
                        request -> {
                            String uri = request.getRequestURI();
                            return uri != null && uri.endsWith(prefix + "/heartbeat");
                        }))
                // No HTTP Basic: it accepted a password on every request, outside the /login
                // rate limit, which allowed unlimited password guessing. Browsers use the form
                // login below; API clients use bearer tokens.
                // Laravel-style form login: GET /login shows the CMS login page,
                // POST /login authenticates (email/password), remember-me supported,
                // and success redirects to ?redirect / the intended URL / home.
                .formLogin(form -> form
                        .loginPage("/login")
                        .loginProcessingUrl("/login")
                        .usernameParameter("email")
                        .passwordParameter("password")
                        .successHandler(new LoginSuccessHandler("/", prefix, adminUrl, adminInThisApp()))
                        .failureHandler(new LoginFailureHandler("/login"))
                        .permitAll())
                // Frontend logout: clear the session and return to the home page, keeping the
                // request's lang/platform prefix (PrefixAwareLogoutSuccessHandler). Extra
                // LogoutHandler beans run first (api mode: end the visitor's API token).
                .logout(logout -> {
                    logoutHandlers.orderedStream().forEach(logout::addLogoutHandler);
                    logout.logoutUrl("/logout")
                            .logoutSuccessHandler(new PrefixAwareLogoutSuccessHandler("/"))
                            .invalidateHttpSession(true)
                            .deleteCookies("JSESSIONID", "remember-me")
                            .permitAll();
                });
        // Persistent login: issue a signed remember-me token cookie only when the
        // "Remember Me" box is checked (the login form's `remember` field) — not
        // on every login. The cookie is HttpOnly (TokenBasedRememberMeServices
        // default) and valid for 14 days. Not in api mode: the cookie would sign the
        // visitor in from the local store without an API token (PHP has none there either).
        // The library's own store first: an app with a sign-in of its own has a second UserDetailsService.
        org.springframework.security.core.userdetails.UserDetailsService userDetailsService = CmsUserDetailsService.pick(userDetailsServices);
        if (!apiMode() && userDetailsService != null) {
            String key = resolveRememberMeKey();
            httpSecurity.rememberMe(rm -> rm
                    .key(key)
                    .rememberMeServices(new CmsRememberMeServices(key, userDetailsService,
                            rememberMeStamps.getIfAvailable())));
        }
        return httpSecurity.build();
    }

    /**
     * BCrypt rounds — mirrors the PHP counterpart's {@code BCRYPT_ROUNDS} (Laravel
     * {@code config/hashing.php}), default 12. Reads {@code htcms.security.bcrypt-rounds},
     * falling back to the {@code BCRYPT_ROUNDS} env var, then 12.
     */
    @org.springframework.beans.factory.annotation.Value("${htcms.security.bcrypt-rounds:${BCRYPT_ROUNDS:12}}")
    private int bcryptRounds;

    /**
     * BCrypt password encoder matching the PHP HashtagCMS (Laravel {@code Hash::make}):
     * same algorithm, same cost, and the same {@code $2y$} hash format so hashes are
     * interchangeable across the PHP and Java editions on a shared user table.
     * Spring's matcher also verifies {@code $2a$}/{@code $2b$}, so pre-existing hashes
     * keep working.
     */
    @Bean
    @ConditionalOnMissingBean(PasswordEncoder.class)
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(BCryptPasswordEncoder.BCryptVersion.$2Y, bcryptRounds);
    }

    @Bean
    @ConditionalOnMissingBean(AuthenticationManager.class)
    public AuthenticationManager authenticationManager(final AuthenticationConfiguration configuration)
            throws Exception {
        return configuration.getAuthenticationManager();
    }

    /**
     * Normalise the configured admin prefix to a leading-slash, no-trailing-slash
     * form (e.g. {@code admin} or {@code /admin/} → {@code /admin}), so the auth
     * matchers are well-formed regardless of how the property is written.
     */
    private static String normalizePrefix(String prefix) {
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
