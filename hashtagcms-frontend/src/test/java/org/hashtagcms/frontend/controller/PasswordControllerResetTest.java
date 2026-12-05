package org.hashtagcms.frontend.controller;

import org.hashtagcms.frontend.render.PageRenderer;
import org.hashtagcms.frontend.service.PasswordResetService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** PHP resetPassword(): after a successful reset the user is signed in and sent home with a banner message. */
class PasswordControllerResetTest {

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void successfulResetSignsInAndGoesHome() {
        PasswordResetService service = mock(PasswordResetService.class);
        when(service.reset("jo@test.com", "tok", "newpass1")).thenReturn(PasswordResetService.ResetResult.SUCCESS);
        AuthenticationManager auth = mock(AuthenticationManager.class);
        Authentication ok = new UsernamePasswordAuthenticationToken("jo@test.com", null, AuthorityUtils.NO_AUTHORITIES);
        when(auth.authenticate(any())).thenReturn(ok);
        RedirectAttributesModelMap ra = new RedirectAttributesModelMap();
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/password/reset");

        String view = new PasswordController(service, auth)
                .update("tok", "jo@test.com", "newpass1", "newpass1", req, new MockHttpServletResponse(), ra);

        assertThat(view).isEqualTo("redirect:/");
        assertThat(ra.getFlashAttributes().get(PageRenderer.CMS_MESSAGE)).isEqualTo("Your password has been reset!");
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isSameAs(ok);
    }

    @Test
    void ifSignInFailsTheUserIsSentToLogin() {
        PasswordResetService service = mock(PasswordResetService.class);
        when(service.reset(any(), any(), any())).thenReturn(PasswordResetService.ResetResult.SUCCESS);
        AuthenticationManager auth = mock(AuthenticationManager.class);
        when(auth.authenticate(any())).thenThrow(new BadCredentialsException("no"));
        String view = new PasswordController(service, auth).update("tok", "jo@test.com", "newpass1", "newpass1",
                new MockHttpServletRequest(), new MockHttpServletResponse(), new RedirectAttributesModelMap());
        assertThat(view).isEqualTo("redirect:/login");
    }
}
