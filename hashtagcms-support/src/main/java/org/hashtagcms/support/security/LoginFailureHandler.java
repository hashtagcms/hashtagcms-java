package org.hashtagcms.support.security;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationFailureHandler;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * On a failed login, redirect back to the login page with an error message
 * (mirrors Laravel's {@code redirect()->withErrors()} + {@code auth.failed}),
 * preserving the {@code redirect} (intended URL) parameter.
 */
public class LoginFailureHandler extends SimpleUrlAuthenticationFailureHandler {

    private final String loginPath;

    /** Laravel {@code auth.failed}. */
    static final String FAILED = "These credentials do not match our records.";

    public LoginFailureHandler(String loginPath) {
        this.loginPath = loginPath;
    }

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                        AuthenticationException exception) throws IOException, ServletException {
        // NOTE: keep this URL context-relative (no getContextPath() prefix).
        // SimpleUrlAuthenticationFailureHandler's DefaultRedirectStrategy already
        // prepends the servlet context path for non-absolute URLs, so adding it here
        // would double it (e.g. /hashtag-cms/hashtag-cms/login). Keep the request's
        // lang/platform prefix so a failed login stays on the localized login page.
        // PHP sendFailedLoginResponse: AJAX / JSON callers get 422 {message, errors: {email: [...]}}.
        if (org.hashtagcms.support.web.RequestKinds.ajaxOrJson(request)) {
            String msg = org.hashtagcms.support.web.RequestKinds.jsonString(FAILED);
            response.setStatus(422);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"message\":" + msg + ",\"errors\":{\"email\":[" + msg + "]}}");
            return;
        }
        String localizedLoginPath = org.hashtagcms.support.web.LangPlatformRedirects.apply(request, loginPath);
        java.util.Map<String, String> old = new java.util.LinkedHashMap<>();
        if (request.getParameter("email") != null) old.put("email", request.getParameter("email"));
        if (request.getParameter("remember") != null) old.put("remember", "on");
        // PHP shows it under the email field and keeps what was typed (old('email'), old('remember')).
        org.hashtagcms.support.web.AuthErrors.put(request, FAILED, "email", old);
        StringBuilder url = new StringBuilder(localizedLoginPath).append("?error_code=1");
        String redirect = request.getParameter("redirect");
        if (redirect != null && !redirect.isBlank()) {
            url.append("&redirect=").append(URLEncoder.encode(redirect, StandardCharsets.UTF_8));
        }
        getRedirectStrategy().sendRedirect(request, response, url.toString());
    }
}
