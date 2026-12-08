package org.hashtagcms.admin.security;

import org.hashtagcms.support.security.CmsPrincipal;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The admin login signs staff in and never a visitor. */
class AdminLoginSuccessHandlerTest {

    private final AdminLoginSuccessHandler handler = new AdminLoginSuccessHandler("/admin");

    private static Authentication user(boolean staff) {
        CmsPrincipal p = new CmsPrincipal() {
            public Long getUserId() { return 7L; }
            public String getDisplayName() { return "U"; }
            public boolean isStaff() { return staff; }
        };
        return new UsernamePasswordAuthenticationToken(p, null, List.of());
    }

    @Test
    void visitorIsSignedOutAndRefused() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/admin/login");
        MockHttpSession session = new MockHttpSession();
        req.setSession(session);
        MockHttpServletResponse res = new MockHttpServletResponse();
        handler.onAuthenticationSuccess(req, res, user(false));
        assertEquals("/admin/login?denied", res.getRedirectedUrl());
        assertTrue(session.isInvalid());
        assertEquals(0, res.getCookie("remember-me").getMaxAge());
    }

    @Test
    void staffGoToTheDashboardOrASafeAdminPage() throws Exception {
        MockHttpServletResponse res = new MockHttpServletResponse();
        handler.onAuthenticationSuccess(new MockHttpServletRequest("POST", "/admin/login"), res, user(true));
        assertEquals("/admin/dashboard", res.getRedirectedUrl());

        for (String unsafe : new String[]{"//evil.example/admin", "/shop", "/admin/login", "https://evil.example/admin"}) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/admin/login");
            req.setParameter("redirect", unsafe);
            res = new MockHttpServletResponse();
            handler.onAuthenticationSuccess(req, res, user(true));
            assertEquals("/admin/dashboard", res.getRedirectedUrl(), unsafe);
        }

        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/admin/login");
        req.setParameter("redirect", "/admin/page?x=1");
        res = new MockHttpServletResponse();
        handler.onAuthenticationSuccess(req, res, user(true));
        assertEquals("/admin/page?x=1", res.getRedirectedUrl());
    }
}
