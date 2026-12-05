package org.hashtagcms.frontend.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.hashtagcms.api.gateway.UserGateway;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.LogoutHandler;

/** On logout, ends the visitor's API token too ({@code POST /user/v1/logout}). The session ends either way. */
public class ApiLogoutHandler implements LogoutHandler {

    private final UserGateway users;

    public ApiLogoutHandler(UserGateway users) {
        this.users = users;
    }

    @Override
    public void logout(HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
        if (authentication instanceof ApiSignInToken t && t.getApiToken() != null) {
            users.logout(new UserGateway.UserSession(t.getUserId(), t.getApiToken()));
        }
    }
}
