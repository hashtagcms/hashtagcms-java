package org.hashtagcms.admin.security;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.hashtagcms.support.security.CmsPrincipal;
import org.hashtagcms.support.web.SafeRedirects;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.security.web.savedrequest.RequestCache;
import org.springframework.security.web.savedrequest.SavedRequest;

import java.io.IOException;
import java.net.URI;

/**
 * After a sign-in on the admin login page: staff go to the admin page they asked for, or the dashboard. Anyone else
 * is signed out again (session and remember-me cookie) and sent back to the login page with a message, so the admin
 * login never signs a visitor in.
 */
public class AdminLoginSuccessHandler implements AuthenticationSuccessHandler {

    private final RequestCache requestCache = new HttpSessionRequestCache();
    private final String adminPrefix;

    public AdminLoginSuccessHandler(String adminPrefix) {
        this.adminPrefix = adminPrefix;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        String ctx = request.getContextPath();
        if (!isStaff(authentication)) {
            SecurityContextHolder.clearContext();
            HttpSession session = request.getSession(false);
            if (session != null) {
                session.invalidate();
            }
            Cookie gone = new Cookie("remember-me", "");
            gone.setMaxAge(0);
            gone.setPath(ctx.isEmpty() ? "/" : ctx);
            gone.setHttpOnly(true);
            response.addCookie(gone);
            response.sendRedirect(ctx + adminPrefix + "/login?denied");
            return;
        }
        response.sendRedirect(target(request, response, ctx));
    }

    /** The admin page asked for before signing in, else {@code redirect} when it is an admin path, else the dashboard. */
    String target(HttpServletRequest request, HttpServletResponse response, String ctx) {
        String admin = ctx + adminPrefix;
        SavedRequest saved = requestCache.getRequest(request, response);
        if (saved != null) {
            requestCache.removeRequest(request, response);
            String path = pathOf(saved.getRedirectUrl());
            if (isAdminPath(path, admin)) {
                return saved.getRedirectUrl();
            }
        }
        String redirect = request.getParameter("redirect");
        if (redirect != null && SafeRedirects.isSafeRelative(redirect) && isAdminPath(pathOf(redirect), admin)
                && !SafeRedirects.isLoginPage(redirect)) {
            return redirect;
        }
        return admin + "/dashboard";
    }

    private static boolean isAdminPath(String path, String admin) {
        return path != null && (path.equals(admin) || path.startsWith(admin + "/"));
    }

    private static String pathOf(String url) {
        try {
            return URI.create(url).getPath();
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static boolean isStaff(Authentication authentication) {
        return authentication != null
                && authentication.getPrincipal() instanceof CmsPrincipal p
                && p.isStaff();
    }
}
