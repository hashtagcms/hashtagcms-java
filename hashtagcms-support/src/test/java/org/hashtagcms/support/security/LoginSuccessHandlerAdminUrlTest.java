package org.hashtagcms.support.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Where staff go after the website login, with and without the admin in this app. */
class LoginSuccessHandlerAdminUrlTest {

    private static Authentication user(boolean staff) {
        CmsPrincipal p = new CmsPrincipal() {
            public Long getUserId() { return 1L; }
            public String getDisplayName() { return "U"; }
            public boolean isStaff() { return staff; }
        };
        return new UsernamePasswordAuthenticationToken(p, null, List.of());
    }

    private static String target(LoginSuccessHandler h, boolean staff) throws Exception {
        MockHttpServletResponse res = new MockHttpServletResponse();
        h.onAuthenticationSuccess(new MockHttpServletRequest("POST", "/login"), res, user(staff));
        return res.getRedirectedUrl();
    }

    @Test
    void staffTarget() throws Exception {
        assertEquals("/admin/dashboard", target(new LoginSuccessHandler("/", "/admin", "", true), true));
        assertEquals("/", target(new LoginSuccessHandler("/", "/admin", "", false), true));
        assertEquals("https://admin.example.com/admin",
                target(new LoginSuccessHandler("/", "/admin", "https://admin.example.com/admin", false), true));
        assertEquals("/", target(new LoginSuccessHandler("/", "/admin", "https://admin.example.com/admin", false), false));
    }
}
