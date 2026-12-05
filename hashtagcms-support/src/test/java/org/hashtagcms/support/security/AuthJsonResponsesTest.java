package org.hashtagcms.support.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import static org.assertj.core.api.Assertions.assertThat;

/** Login and logout answer AJAX / JSON callers with JSON, as PHP's LoginController does. */
class AuthJsonResponsesTest {

    private static MockHttpServletRequest ajax() {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/login");
        req.addHeader("X-Requested-With", "XMLHttpRequest");
        return req;
    }

    @Test
    void ajaxLoginSuccessIsJsonWithRedirect() throws Exception {
        MockHttpServletRequest req = ajax();
        req.setParameter("redirect", "/blog");
        MockHttpServletResponse res = new MockHttpServletResponse();
        new LoginSuccessHandler("/").onAuthenticationSuccess(req, res, new UsernamePasswordAuthenticationToken("u", "p"));
        assertThat(res.getStatus()).isEqualTo(200);
        assertThat(res.getRedirectedUrl()).isNull();
        assertThat(res.getContentAsString()).isEqualTo("{\"message\":\"Login successful\",\"redirect\":\"/blog\"}");
    }

    @Test
    void plainLoginSuccessStillRedirects() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/login");
        req.setParameter("redirect", "/blog");
        MockHttpServletResponse res = new MockHttpServletResponse();
        new LoginSuccessHandler("/").onAuthenticationSuccess(req, res, new UsernamePasswordAuthenticationToken("u", "p"));
        assertThat(res.getRedirectedUrl()).isEqualTo("/blog");
    }

    @Test
    void ajaxLoginFailureIs422WithFieldErrors() throws Exception {
        MockHttpServletResponse res = new MockHttpServletResponse();
        new LoginFailureHandler("/login").onAuthenticationFailure(ajax(), res, new BadCredentialsException("x"));
        assertThat(res.getStatus()).isEqualTo(422);
        assertThat(res.getContentAsString()).contains("\"message\":\"These credentials do not match our records.\"")
                .contains("\"errors\":{\"email\":[\"These credentials do not match our records.\"]}");
    }

    @Test
    void jsonLogoutIs204AndPlainLogoutRedirects() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/logout");
        req.addHeader("Accept", "application/json");
        MockHttpServletResponse res = new MockHttpServletResponse();
        new PrefixAwareLogoutSuccessHandler("/").onLogoutSuccess(req, res, null);
        assertThat(res.getStatus()).isEqualTo(204);
        assertThat(res.getRedirectedUrl()).isNull();

        res = new MockHttpServletResponse();
        new PrefixAwareLogoutSuccessHandler("/").onLogoutSuccess(new MockHttpServletRequest("POST", "/logout"), res, null);
        assertThat(res.getRedirectedUrl()).isEqualTo("/");
    }
}
