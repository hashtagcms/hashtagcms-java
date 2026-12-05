package org.hashtagcms.support.security;

import org.hashtagcms.support.web.LangPlatformRedirects;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;

import java.io.IOException;

/**
 * Post-logout redirect that keeps the request's {@code /[lang]/[platform]} URL prefix, so a
 * logout from {@code /hi/web/logout} returns to the localized home ({@code /hi/web/}) rather
 * than the default-language home — the logout counterpart of {@code htcms_get_path}.
 */
public class PrefixAwareLogoutSuccessHandler implements LogoutSuccessHandler {

    private final String defaultTargetUrl;

    public PrefixAwareLogoutSuccessHandler(String defaultTargetUrl) {
        this.defaultTargetUrl = defaultTargetUrl;
    }

    @Override
    public void onLogoutSuccess(HttpServletRequest request, HttpServletResponse response,
                                Authentication authentication) throws IOException, ServletException {
        // PHP logout: a JSON caller gets 204 No Content instead of a redirect.
        if (org.hashtagcms.support.web.RequestKinds.wantsJson(request)) {
            response.setStatus(HttpServletResponse.SC_NO_CONTENT);
            return;
        }
        String ctx = request.getContextPath() == null ? "" : request.getContextPath();
        response.sendRedirect(ctx + LangPlatformRedirects.apply(request, defaultTargetUrl));
    }
}
