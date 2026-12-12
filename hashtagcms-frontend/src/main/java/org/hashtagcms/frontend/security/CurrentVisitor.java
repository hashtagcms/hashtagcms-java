package org.hashtagcms.frontend.security;

import org.hashtagcms.api.gateway.UserGateway;
import org.hashtagcms.support.security.CmsPrincipal;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * The visitor of the current request, in either mode: signed in with the database form login or through the API
 * ({@link ApiSignInToken}). Reads the user through {@link CmsPrincipal}, so it needs no database classes.
 */
public final class CurrentVisitor {

    private CurrentVisitor() {
    }

    /** The authentication when someone is signed in, else null. */
    public static Authentication authentication() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        return a != null && a.isAuthenticated() && !(a instanceof AnonymousAuthenticationToken) ? a : null;
    }

    public static boolean isSignedIn() {
        return authentication() != null;
    }

    /** The account id, or null. */
    public static Long userId() {
        Authentication a = authentication();
        if (a == null) return null;
        if (a instanceof ApiSignInToken t && t.getUserId() != null) return t.getUserId();
        return a.getPrincipal() instanceof CmsPrincipal p ? p.getUserId() : null;
    }

    /** The API token of a visitor signed in through the API, or null. */
    public static String apiToken() {
        return authentication() instanceof ApiSignInToken t ? t.getApiToken() : null;
    }

    /** The visitor for {@link UserGateway} calls, or null when nobody is signed in. */
    public static UserGateway.UserSession session() {
        Long id = userId();
        return id == null ? null : new UserGateway.UserSession(id, apiToken());
    }

    /** The display name, or an empty string. */
    public static String name() {
        Authentication a = authentication();
        if (a == null) return "";
        String name = a.getPrincipal() instanceof CmsPrincipal p ? p.getDisplayName() : null;
        return name != null ? name : "";
    }

    /** The sign-in e-mail (the login name), or an empty string. */
    public static String email() {
        Authentication a = authentication();
        String name = a == null ? null : a.getName();
        return name != null && name.contains("@") ? name : "";
    }

    /** Whether the signed-in user is staff. */
    public static boolean isStaff() {
        Authentication a = authentication();
        if (a == null) return false;
        return a.getPrincipal() instanceof CmsPrincipal p && p.isStaff();
    }
}
