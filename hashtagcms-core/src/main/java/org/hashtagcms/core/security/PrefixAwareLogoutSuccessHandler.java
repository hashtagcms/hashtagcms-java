package org.hashtagcms.core.security;

import org.hashtagcms.core.web.LangPlatformRedirects;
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
        String ctx = request.getContextPath() == null ? "" : request.getContextPath();
        response.sendRedirect(ctx + LangPlatformRedirects.apply(request, defaultTargetUrl));
    }
}
