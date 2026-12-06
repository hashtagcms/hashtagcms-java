package org.hashtagcms.api.security;

import org.hashtagcms.core.security.CustomUserDetails;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

/**
 * A request signed in with an API bearer token ({@code Authorization: Bearer <id>|<random>}), as opposed to a
 * session cookie. Endpoints that PHP puts behind {@code auth:sanctum} in its stateless {@code api} group, such as
 * the private cache API, accept only this: a cookie rides along on a forged cross-site request, a bearer token
 * does not, and API requests carry no CSRF token.
 */
public class ApiBearerAuthentication extends UsernamePasswordAuthenticationToken {

    public ApiBearerAuthentication(CustomUserDetails principal) {
        super(principal, null, principal.getAuthorities());
    }
}
