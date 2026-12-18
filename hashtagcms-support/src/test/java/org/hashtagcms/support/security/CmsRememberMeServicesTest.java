package org.hashtagcms.support.security;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/** The remember-me cookie stops working once the user's stamp changes ("log out other devices"). */
class CmsRememberMeServicesTest {

    private final UserDetails user = User.withUsername("a@b.test").password("{noop}hash").roles("USER").build();
    private final Map<String, String> stamps = new HashMap<>();
    private final CmsRememberMeServices services =
            new CmsRememberMeServices("key", username -> user, stamps::get);

    private Cookie issue() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setParameter(CmsRememberMeServices.PARAMETER, "on");
        MockHttpServletResponse response = new MockHttpServletResponse();
        Authentication auth = new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities());
        services.loginSuccess(request, response, auth);
        return response.getCookie(CmsRememberMeServices.COOKIE_NAME);
    }

    private Authentication autoLogin(Cookie cookie) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(cookie);
        return services.autoLogin(request, new MockHttpServletResponse());
    }

    @Test
    void aNewStampEndsOldCookies() {
        stamps.put("a@b.test", "first");
        Cookie cookie = issue();
        assertNotNull(autoLogin(cookie));
        stamps.put("a@b.test", "second");
        assertNull(autoLogin(cookie));
        assertNotNull(autoLogin(issue()), "a cookie issued after the change works");
    }

    @Test
    void aUserWithoutAStampKeepsThePlainSignature() {
        Cookie cookie = issue();
        assertNotNull(autoLogin(cookie));
        CmsRememberMeServices noStamps = new CmsRememberMeServices("key", username -> user, null);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(cookie);
        assertNotNull(noStamps.autoLogin(request, new MockHttpServletResponse()));
    }

    @Test
    void reissueWritesACookieOnlyWhenTheBrowserHasOne() {
        Authentication auth = new UsernamePasswordAuthenticationToken(user, null, List.of());
        MockHttpServletResponse none = new MockHttpServletResponse();
        services.reissueIfPresent(new MockHttpServletRequest(), none, auth);
        assertNull(none.getCookie(CmsRememberMeServices.COOKIE_NAME));

        MockHttpServletRequest withCookie = new MockHttpServletRequest();
        withCookie.setCookies(issue());
        MockHttpServletResponse fresh = new MockHttpServletResponse();
        services.reissueIfPresent(withCookie, fresh, auth);
        assertNotNull(fresh.getCookie(CmsRememberMeServices.COOKIE_NAME));
    }
}
