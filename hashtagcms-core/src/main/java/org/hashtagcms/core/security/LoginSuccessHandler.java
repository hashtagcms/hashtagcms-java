package org.hashtagcms.core.security;

import org.hashtagcms.core.config.UserType;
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
 *   <li>otherwise route by user type: staff &rarr; {@code /admin/dashboard}, visitor &rarr; home.</li>
 * </ol>
 */
public class LoginSuccessHandler implements AuthenticationSuccessHandler {

    private final RequestCache requestCache = new HttpSessionRequestCache();
    private final String defaultTargetUrl;
    private final String adminPrefix;

    public LoginSuccessHandler(String defaultTargetUrl) {
        this(defaultTargetUrl, "/admin");
    }

    public LoginSuccessHandler(String defaultTargetUrl, String adminPrefix) {
        this.defaultTargetUrl = defaultTargetUrl;
        this.adminPrefix = (adminPrefix == null || adminPrefix.isBlank()) ? "/admin" : adminPrefix;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException, ServletException {
        // 1) explicit, app-relative redirect (e.g. the required-login bounce target)
        String target = target(request, response, authentication);
        // PHP sendLoginResponse: AJAX / JSON callers get {message, redirect} instead of a redirect.
        if (org.hashtagcms.core.web.RequestKinds.ajaxOrJson(request)) {
            response.setStatus(HttpServletResponse.SC_OK);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"message\":\"Login successful\",\"redirect\":"
                    + org.hashtagcms.core.web.RequestKinds.jsonString(target) + "}");
            return;
        }
        response.sendRedirect(target);
    }

    /** Where the signed-in user goes next. */
    private String target(HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
        String redirect = request.getParameter("redirect");
        if (isSafeRelative(redirect) && !org.hashtagcms.core.web.SafeRedirects.isLoginPage(redirect)) {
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
        return isStaff(authentication)
                ? ctx + adminPrefix + "/dashboard"
                : ctx + org.hashtagcms.core.web.LangPlatformRedirects.apply(request, defaultTargetUrl);
    }

    private boolean isStaff(Authentication authentication) {
        return authentication != null
                && authentication.getPrincipal() instanceof CustomUserDetails cud
                && cud.getUser() != null
                && cud.getUser().getUserType() == UserType.Staff;
    }

    /** Only allow same-app relative redirects (avoid open-redirect). */
    private boolean isSafeRelative(String url) {
        return org.hashtagcms.core.web.SafeRedirects.isSafeRelative(url);
    }
}
