package org.hashtagcms.support.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.rememberme.TokenBasedRememberMeServices;

/**
 * The remember-me cookie every HashtagCMS chain (website and admin) uses: cookie {@code remember-me}, form field
 * {@code remember}, 14 days, only when the box is ticked. Its signature also covers the user's
 * {@link RememberMeStamp}, so a new stamp ends the user's remember-me cookies on every device.
 */
public class CmsRememberMeServices extends TokenBasedRememberMeServices {

    public static final String COOKIE_NAME = "remember-me";
    public static final String PARAMETER = "remember";
    public static final int VALIDITY_SECONDS = 60 * 60 * 24 * 14;

    private final RememberMeStamp stamp;

    public CmsRememberMeServices(String key, UserDetailsService users, RememberMeStamp stamp) {
        super(key, users);
        this.stamp = stamp;
        setCookieName(COOKIE_NAME);
        setParameter(PARAMETER);
        setTokenValiditySeconds(VALIDITY_SECONDS);
        setAlwaysRemember(false);
    }

    @Override
    protected String makeTokenSignature(long tokenExpiryTime, String username, String password,
                                        RememberMeTokenAlgorithm algorithm) {
        return super.makeTokenSignature(tokenExpiryTime, username, withStamp(username, password), algorithm);
    }

    @Override
    @SuppressWarnings("deprecation")
    protected String makeTokenSignature(long tokenExpiryTime, String username, String password) {
        return super.makeTokenSignature(tokenExpiryTime, username, withStamp(username, password));
    }

    private String withStamp(String username, String password) {
        String s = stamp == null || username == null ? null : stamp.stamp(username);
        return s == null || s.isBlank() ? password : password + ":" + s;
    }

    /**
     * Writes a fresh cookie for this browser when it already has one, so that after the stamp changes the device
     * that asked keeps its own remember-me sign-in.
     */
    public void reissueIfPresent(HttpServletRequest request, HttpServletResponse response, Authentication auth) {
        String cookie = extractRememberMeCookie(request);
        if (cookie != null && !cookie.isEmpty() && auth != null) {
            onLoginSuccess(request, response, auth);
        }
    }
}
