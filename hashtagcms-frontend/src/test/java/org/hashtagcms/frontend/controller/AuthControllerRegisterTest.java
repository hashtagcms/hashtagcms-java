package org.hashtagcms.frontend.controller;

import org.hashtagcms.core.model.User;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Sign-up validation and the registration switch on the frontend AuthController. */
class AuthControllerRegisterTest {

    private final AuthenticationManager authManager = mock(AuthenticationManager.class);
    private final UserRepository users = mock(UserRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final AuthController controller = new AuthController(authManager, users, encoder);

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
        verify(users, never()).save(any(User.class));
    }

    @Test
    void duplicateEmailSavesNothing() {
        when(users.getUserByEmail("jane@example.com")).thenReturn(Optional.of(new User()));
        String view = register("Jane", " jane@example.com ", "longenough", "longenough");
        assertTrue(view.contains("/register?error_code=1"), view);
        verify(users, never()).save(any(User.class));
    }

    @Test
    void disabledRegistrationSavesNothing() {
        ReflectionTestUtils.setField(controller, "registrationEnabled", false);
        String view = register("Jane", "jane@example.com", "longenough", "longenough");
        assertTrue(view.contains("/login?error_code=1"), view);
        verify(users, never()).save(any(User.class));
    }

    @Test
    void validRegistrationSavesTrimmedUser() {
        when(users.getUserByEmail("jane@example.com")).thenReturn(Optional.empty());
        when(encoder.encode("longenough")).thenReturn("ENC");
        register("  Jane  ", " jane@example.com ", "longenough", "longenough");
        verify(users).save(argThat(u -> "Jane".equals(u.getName())
                && "jane@example.com".equals(u.getEmail()) && "ENC".equals(u.getPassword())));
    }
}
