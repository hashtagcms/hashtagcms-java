package org.hashtagcms.api.security;

import org.hashtagcms.api.config.ApiProperties;
import org.hashtagcms.api.config.ApiWebConfig;
import org.hashtagcms.api.service.ApiTokenService;
import org.hashtagcms.core.model.User;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.hashtagcms.core.security.CustomUserDetails;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Resolves a Sanctum-style {@code Authorization: Bearer <id>|<random>} header (see
 * {@link ApiTokenService}) into a real {@link Authentication} on {@code /api/**}
 * requests, so endpoints that check {@link SecurityContextHolder} — e.g.
 * {@code CacheController.requireAuth()} — work the same way whether the caller used a
 * session cookie or a bearer token. Previously nothing did this: a bearer-token API
 * client could never pass those checks at all (controllers either read the token
 * ad hoc via {@code currentUser(auth)}, bypassing Spring Security's context entirely,
 * or saw no authentication and got 401).
 *
 * <p>Registered with no explicit {@code @Order} (lowest precedence), so it runs after
 * Spring Security's own internal filter chain has already tried session/remember-me
 * authentication — only stepping in when that left the context empty or anonymous, and
 * only for {@code /api/**}.</p>
 */
@Component
public class BearerTokenAuthenticationFilter extends OncePerRequestFilter {

    private final ApiTokenService apiTokenService;
    private final UserRepository userRepository;

    /** The API URL prefix with a trailing slash, e.g. {@code /api/}; follows {@code htcms.api.prefix}. */
    private String apiPrefix = "/api/";

    public BearerTokenAuthenticationFilter(ApiTokenService apiTokenService, UserRepository userRepository) {
        this.apiTokenService = apiTokenService;
        this.userRepository = userRepository;
    }

    /** Uses the same prefix resolution as the API controllers, so a custom prefix is honoured. */
    @Autowired
    void setPrefix(Environment env, org.springframework.beans.factory.ObjectProvider<ApiProperties> properties) {
        String p = ApiWebConfig.resolvePrefix(env, properties.getIfAvailable());
        this.apiPrefix = (p == null || p.isBlank() ? "/api" : p) + "/";
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!request.getServletPath().startsWith(apiPrefix)) {
            chain.doFilter(request, response);
            return;
        }

        Authentication existing = SecurityContextHolder.getContext().getAuthentication();
        boolean alreadyAuthenticated = existing != null && existing.isAuthenticated()
                && !(existing instanceof AnonymousAuthenticationToken);

        if (!alreadyAuthenticated) {
            String header = request.getHeader("Authorization");
            Long userId = header != null ? apiTokenService.resolveUserId(header) : null;
            if (userId != null) {
                userRepository.findById(userId.intValue()).ifPresent(this::authenticate);
            }
        }

        chain.doFilter(request, response);
    }

    private void authenticate(User user) {
        CustomUserDetails principal = new CustomUserDetails(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }
}
