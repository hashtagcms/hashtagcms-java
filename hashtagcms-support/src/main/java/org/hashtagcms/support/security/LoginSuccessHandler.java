package org.hashtagcms.support.security;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.security.web.savedrequest.RequestCache;
import org.springframework.security.web.savedrequest.SavedRequest;

import java.io.IOException;

/**
 * Post-login redirect, mirroring Laravel:
 * <ol>
 *   <li>an explicit app-relative {@code redirect} parameter wins;</li>
 *   <li>otherwise the originally-requested (saved) URL — Laravel's {@code intended()};</li>
 *   <li>otherwise route by user type: staff &rarr; {@code htcms.admin.url} when set, else this app's
 *       {@code /admin/dashboard} when it has the admin module, else home; visitor &rarr; home.</li>
 * </ol>
 */
public class LoginSuccessHandler implements AuthenticationSuccessHandler {

    private final RequestCache requestCache = new HttpSessionRequestCache();
    private final String defaultTargetUrl;
    private final String adminPrefix;
    private final String adminUrl;
    private final boolean adminInThisApp;

    public LoginSuccessHandler(String defaultTargetUrl) {
        this(defaultTargetUrl, "/admin");
    }

    public LoginSuccessHandler(String defaultTargetUrl, String adminPrefix) {
        this(defaultTargetUrl, adminPrefix, null, true);
    }

    /**
     * @param adminUrl       {@code htcms.admin.url}: where staff go when it is set (the admin on another server)
     * @param adminInThisApp whether this app has the admin panel; when it hasn't and no {@code adminUrl} is set, staff
     *                       go home like visitors
     */
    public LoginSuccessHandler(String defaultTargetUrl, String adminPrefix, String adminUrl, boolean adminInThisApp) {
        this.defaultTargetUrl = defaultTargetUrl;
        this.adminPrefix = (adminPrefix == null || adminPrefix.isBlank()) ? "/admin" : adminPrefix;
        this.adminUrl = adminUrl == null ? "" : adminUrl.trim();
        this.adminInThisApp = adminInThisApp;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException, ServletException {
        // 1) explicit, app-relative redirect (e.g. the required-login bounce target)
        String target = target(request, response, authentication);
        // PHP sendLoginResponse: AJAX / JSON callers get {message, redirect} instead of a redirect.
        if (org.hashtagcms.support.web.RequestKinds.ajaxOrJson(request)) {
            response.setStatus(HttpServletResponse.SC_OK);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"message\":\"Login successful\",\"redirect\":"
                    + org.hashtagcms.support.web.RequestKinds.jsonString(target) + "}");
            return;
        }
        response.sendRedirect(target);
    }

    /** Where the signed-in user goes next. */
    private String target(HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
        String redirect = request.getParameter("redirect");
        if (isSafeRelative(redirect) && !org.hashtagcms.support.web.SafeRedirects.isLoginPage(redirect)) {
            return redirect;
        }
        // 2) the request that triggered login (intended URL)
        SavedRequest saved = requestCache.getRequest(request, response);
        if (saved != null) {
            return saved.getRedirectUrl();
        }
        // 3) route by user type. Staff go to the (never-prefixed) admin panel; a visitor goes
        // to the default target, keeping the request's lang/platform prefix so they stay in the
        // same language (mirrors htcms_get_path).
        String ctx = request.getContextPath();
        if (isStaff(authentication)) {
            if (!adminUrl.isEmpty()) {
                return adminUrl;
            }
            if (adminInThisApp) {
                return ctx + adminPrefix + "/dashboard";
            }
        }
        return ctx + org.hashtagcms.support.web.LangPlatformRedirects.apply(request, defaultTargetUrl);
    }

    private boolean isStaff(Authentication authentication) {
        return authentication != null
                && authentication.getPrincipal() instanceof CmsPrincipal p
                && p.isStaff();
    }

    /** Only allow same-app relative redirects (avoid open-redirect). */
    private boolean isSafeRelative(String url) {
        return org.hashtagcms.support.web.SafeRedirects.isSafeRelative(url);
    }
}
