package org.hashtagcms.frontend.security;

import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;

import java.io.Serial;

/**
 * The authentication of a visitor signed in through the API. It carries the API token, so later calls for this
 * visitor (profile, logout, members-only pages) can send it. Spring Security keeps it in the HTTP session.
 *
 * <p>The principal is the local user when the app has a user store (a bundle in {@code api} mode, so the admin keeps
 * working), else a {@link VisitorPrincipal}.</p>
 */
public final class ApiSignInToken extends AbstractAuthenticationToken {

    @Serial
    private static final long serialVersionUID = 1L;

    private final UserDetails principal;
    private final Long userId;
    private final String apiToken;

    public ApiSignInToken(UserDetails principal, Long userId, String apiToken) {
        super(principal.getAuthorities());
        this.principal = principal;
        this.userId = userId;
        this.apiToken = apiToken;
        setAuthenticated(true);
    }

    @Override
    public Object getPrincipal() {
        return principal;
    }

    /** No password is kept. */
    @Override
    public Object getCredentials() {
        return null;
    }

    /** The account id the API returned. */
    public Long getUserId() {
        return userId;
    }

    public String getApiToken() {
        return apiToken;
    }
}
