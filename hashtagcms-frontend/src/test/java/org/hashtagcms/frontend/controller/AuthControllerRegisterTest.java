package org.hashtagcms.frontend.controller;

import org.hashtagcms.api.gateway.UserGateway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Sign-up validation and the registration switch on the frontend AuthController. */
class AuthControllerRegisterTest {

    private final AuthenticationManager authManager = mock(AuthenticationManager.class);
    private final UserGateway users = mock(UserGateway.class);
    private final AuthController controller = new AuthController(authManager, users);

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private String register(String name, String email, String password, String confirm) {
        return controller.register(name, email, password, confirm, null,
                new MockHttpServletRequest("POST", "/register"), new MockHttpServletResponse());
    }

    @Test
    void validInputPasses() {
        assertNull(AuthController.validate("Jane", "jane@example.com", "longenough", "longenough"));
    }

    @Test
    void rejectsBlankName() {
        assertNotNull(AuthController.validate("", "jane@example.com", "longenough", "longenough"));
    }

    @Test
    void rejectsBadEmail() {
        assertNotNull(AuthController.validate("Jane", "not-an-email", "longenough", "longenough"));
        assertNotNull(AuthController.validate("Jane", "a b@example.com", "longenough", "longenough"));
    }

    @Test
    void rejectsShortPassword() {
        assertNotNull(AuthController.validate("Jane", "jane@example.com", "short", "short"));
        assertNull(AuthController.validate("Jane", "jane@example.com", "sixchr", "sixchr")); // PHP min:6
    }

    @Test
    void requiresMatchingConfirmation() {
        assertNotNull(AuthController.validate("Jane", "jane@example.com", "longenough", null));
        assertNotNull(AuthController.validate("Jane", "jane@example.com", "longenough", "different1"));
    }

    @Test
    void rejectsOverlongFields() {
        String longName = "x".repeat(AuthController.MAX_FIELD_LENGTH + 1);
        assertNotNull(AuthController.validate(longName, "jane@example.com", "longenough", "longenough"));
    }

    @Test
    void invalidInputSavesNothing() {
        String view = register("Jane", "jane@example.com", "short", "short");
        assertTrue(view.startsWith("redirect:") && view.contains("/register?error_code=1"), view);
        verify(users, never()).register(any(), any(), any());
    }

    @Test
    void duplicateEmailSavesNothing() {
        when(users.emailExists("jane@example.com")).thenReturn(true);
        String view = register("Jane", " jane@example.com ", "longenough", "longenough");
        assertTrue(view.contains("/register?error_code=1"), view);
        verify(users, never()).register(any(), any(), any());
    }

    @Test
    void disabledRegistrationSavesNothing() {
        ReflectionTestUtils.setField(controller, "registrationEnabled", false);
        String view = register("Jane", "jane@example.com", "longenough", "longenough");
        assertTrue(view.contains("/login?error_code=1"), view);
        verify(users, never()).register(any(), any(), any());
    }

    @Test
    void validRegistrationSavesTrimmedUser() {
        when(users.emailExists("jane@example.com")).thenReturn(false);
        register("  Jane  ", " jane@example.com ", "longenough", "longenough");
        // The password goes as typed; the user gateway hashes it where it is stored.
        verify(users).register("Jane", "jane@example.com", "longenough");
    }
}
