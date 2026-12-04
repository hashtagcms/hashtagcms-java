package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.service.ViewRenderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;

import java.lang.reflect.Method;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

/**
 * LoginController only serves {@code /admin/get-user-rights}. The old JSON
 * register/login endpoints must stay gone: sign-in is form login on {@code /login},
 * sign-up is the frontend {@code AuthController}.
 */
@ExtendWith(MockitoExtension.class)
class LoginControllerTest {

    @Mock private ViewRenderer viewRenderer;
    @InjectMocks private LoginController loginController;

    @Test
    void returnsCurrentUserRights() {
        when(viewRenderer.currentUserRights()).thenReturn(Set.of("read", "edit"));

        ResponseEntity<Set<String>> resp = loginController.getUser();

        assertEquals(HttpStatus.OK, resp.getStatusCode());
        assertEquals(Set.of("read", "edit"), resp.getBody());
    }

    @Test
    void exposesNoPostEndpoints() {
        for (Method m : LoginController.class.getDeclaredMethods()) {
            assertNull(m.getAnnotation(PostMapping.class),
                    "LoginController must not expose POST endpoints: " + m.getName());
        }
    }
}
