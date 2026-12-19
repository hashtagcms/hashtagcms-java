package org.hashtagcms.frontend.security;

import lombok.extern.slf4j.Slf4j;
import org.hashtagcms.api.gateway.UserGateway;
import org.hashtagcms.support.security.CmsUserDetailsService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.Optional;

/**
 * Signs visitors in through the API ({@code POST /public/user/v1/login}) for a frontend in {@code api} mode, the
 * Java counterpart of PHP's {@code ExternalApiUserProvider}. Registered in {@code api} mode in place of the database
 * provider, so the login form and the sign-in after registering both use it.
 *
 * <p>The result is an {@link ApiSignInToken} holding the API token. When the app also has a local user store (a
 * bundle running in {@code api} mode), the principal is the local user, so the admin's checks still work; otherwise
 * it is a {@link VisitorPrincipal}.</p>
 */
@Slf4j
public class ApiAuthenticationProvider implements AuthenticationProvider {

    private final UserGateway users;
    private final ObjectProvider<UserDetailsService> localUsers;

    public ApiAuthenticationProvider(UserGateway users, ObjectProvider<UserDetailsService> localUsers) {
        this.users = users;
        this.localUsers = localUsers;
    }

    @Override
    public Authentication authenticate(Authentication authentication) throws AuthenticationException {
        String email = authentication.getName() == null ? "" : authentication.getName().trim();
        Object credentials = authentication.getCredentials();
        String password = credentials == null ? "" : credentials.toString();
        if (email.isEmpty() || password.isEmpty()) {
            throw new BadCredentialsException("Bad credentials");
        }
        Optional<UserGateway.SignedIn> signedIn;
        try {
            signedIn = users.login(email, password);
        } catch (RuntimeException e) {
            log.error("[frontend] sign-in through the API failed: {}", e.getMessage());
            throw new AuthenticationServiceException("The sign-in service is not available.", e);
        }
        UserGateway.SignedIn s = signedIn.orElseThrow(() -> new BadCredentialsException("Bad credentials"));
        UserGateway.UserAccount account = s.account();
        return new ApiSignInToken(principal(account, s.userType()), account.id(), s.apiToken());
    }

    private UserDetails principal(UserGateway.UserAccount account, String userType) {
        UserDetailsService local = CmsUserDetailsService.pick(localUsers);
        if (local != null && account.email() != null) {
            try {
                return local.loadUserByUsername(account.email());
            } catch (UsernameNotFoundException ignored) {
                // not in the local store: a visitor known only to the API
            }
        }
        return new VisitorPrincipal(account.id(), account.name(), account.email(), userType);
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return UsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication);
    }
}
