package org.hashtagcms.api.controller;

import org.hashtagcms.api.service.ApiTokenService;
import org.hashtagcms.core.config.UserType;
import org.hashtagcms.core.model.User;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Token-based API auth: login / me / logout, with the token service mocked. */
class ApiAuthControllerTest {

    private UserRepository userRepository;
    private PasswordEncoder encoder;
    private ApiTokenService tokenService;
    private ApiAuthController controller;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        encoder = mock(PasswordEncoder.class);
        tokenService = mock(ApiTokenService.class);
        controller = new ApiAuthController(userRepository, encoder, tokenService, mock(JdbcTemplate.class));
    }

    private User user() {
        User u = User.builder().name("Jo").email("jo@test.com").password("ENC").userType(UserType.Visitor).build();
        u.setId(7L);
        return u;
    }

    @Test
    void loginSuccessIssuesToken() {
        when(userRepository.getUserByEmail("jo@test.com")).thenReturn(Optional.of(user()));
        when(encoder.matches("secret123", "ENC")).thenReturn(true);
        when(tokenService.issue(eq(7L), anyString())).thenReturn("7|abc");

        ResponseEntity<?> r = controller.login("jo@test.com", "secret123");

        assertThat(r.getStatusCode().value()).isEqualTo(200);
        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) r.getBody();
        assertThat(body).containsKey("user").containsKey("token");
    }

    @Test
    void loginWrongPasswordIs422() {
        when(userRepository.getUserByEmail("jo@test.com")).thenReturn(Optional.of(user()));
        when(encoder.matches(anyString(), anyString())).thenReturn(false);
        assertThat(controller.login("jo@test.com", "secret123").getStatusCode().value()).isEqualTo(422);
        verify(tokenService, never()).issue(anyLong(), anyString());
    }

    @Test
    void loginShortPasswordIs422() {
        assertThat(controller.login("jo@test.com", "123").getStatusCode().value()).isEqualTo(422);
    }

    @Test
    void meReturnsUserForValidToken() {
        when(tokenService.resolveUserId("Bearer 7|abc")).thenReturn(7L);
        when(userRepository.findById(7)).thenReturn(Optional.of(user()));
        ResponseEntity<?> r = controller.me("Bearer 7|abc");
        assertThat(r.getStatusCode().value()).isEqualTo(200);
    }

    @Test
    void meIs401WithoutValidToken() {
        when(tokenService.resolveUserId(any())).thenReturn(null);
        assertThat(controller.me("Bearer bad").getStatusCode().value()).isEqualTo(401);
    }

    @Test
    void logoutRevokesToken() {
        when(tokenService.resolveUserId("Bearer 7|abc")).thenReturn(7L);
        when(userRepository.findById(7)).thenReturn(Optional.of(user()));
        ResponseEntity<?> r = controller.logout("Bearer 7|abc");
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        verify(tokenService).revoke("Bearer 7|abc");
    }

    @Test
    void logoutWithoutValidTokenIs401() {
        when(tokenService.resolveUserId(any())).thenReturn(null);
        assertThat(controller.logout(null).getStatusCode().value()).isEqualTo(401);
        org.mockito.Mockito.verify(tokenService, org.mockito.Mockito.never()).revoke(any());
    }

    @Test
    void registerSuccessIssuesToken() {
        when(userRepository.getUserByEmail("new@test.com")).thenReturn(Optional.empty());
        when(encoder.encode("password123")).thenReturn("ENC_PASS");
        User saved = User.builder().name("Newbie").email("new@test.com").password("ENC_PASS").userType(UserType.Visitor).build();
        saved.setId(99L);
        when(userRepository.save(any(User.class))).thenReturn(saved);
        when(tokenService.issue(eq(99L), anyString())).thenReturn("99|token");

        ResponseEntity<?> r = controller.register("Newbie", "new@test.com", "password123", "password123");
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) r.getBody();
        assertThat(body).containsKey("user").containsKey("token");
    }

    @Test
    void registerDuplicateEmailIs422() {
        when(userRepository.getUserByEmail("jo@test.com")).thenReturn(Optional.of(user()));
        ResponseEntity<?> r = controller.register("Jo", "jo@test.com", "password123", "password123");
        assertThat(r.getStatusCode().value()).isEqualTo(422);
    }

    @Test
    void registerPasswordMismatchIs422() {
        ResponseEntity<?> r = controller.register("Jo", "other@test.com", "password123", "differentPass");
        assertThat(r.getStatusCode().value()).isEqualTo(422);
    }

    @Test
    void tokenPayloadCarriesExpiresAtFromLoginSession() {
        org.hashtagcms.api.config.ApiProperties props = new org.hashtagcms.api.config.ApiProperties();
        props.setLoginSession("+ 30 days");
        controller.setApiProperties(props);
        java.time.ZonedDateTime issued = java.time.ZonedDateTime.of(2026, 1, 1, 10, 0, 0, 0, java.time.ZoneOffset.UTC);
        assertThat(controller.expiresAt(issued)).isEqualTo("2026-01-31T10:00:00.000Z");

        Map<String, Object> payload = controller.tokenPayload("1|abc");
        assertThat(payload).containsKeys("access_token", "scope", "expires_at");
    }

    @Test
    void expiresAtDefaultsToOneYear() {
        java.time.ZonedDateTime issued = java.time.ZonedDateTime.of(2026, 1, 1, 10, 0, 0, 0, java.time.ZoneOffset.UTC);
        assertThat(controller.expiresAt(issued)).isEqualTo("2027-01-01T10:00:00.000Z");
    }

    @Test
    @SuppressWarnings("unchecked")
    void loginReturnsUserResourceAndArrayScopeLikePhp() {
        User u = user();
        org.hashtagcms.core.model.Role role = new org.hashtagcms.core.model.Role();
        role.setName("editor");
        org.hashtagcms.core.model.Site site = new org.hashtagcms.core.model.Site();
        site.setContext("htcms");
        u.setRoles(java.util.List.of(role));
        u.setSites(java.util.List.of(site));
        u.setGoogleUserId("g-1");
        org.hashtagcms.core.repo.jparepos.UserProfileRepository profiles =
                mock(org.hashtagcms.core.repo.jparepos.UserProfileRepository.class);
        org.hashtagcms.core.model.UserProfile profile = org.hashtagcms.core.model.UserProfile.builder()
                .userId(7L).mobile("12345").dateOfBirth(java.time.LocalDate.of(2000, 2, 3)).build();
        when(profiles.findByUserIdAndDeletedAtIsNull(7L)).thenReturn(Optional.of(profile));
        controller = new ApiAuthController(userRepository, encoder, tokenService, mock(JdbcTemplate.class), profiles);
        when(userRepository.getUserByEmail("jo@test.com")).thenReturn(Optional.of(u));
        when(encoder.matches("secret123", "ENC")).thenReturn(true);
        when(tokenService.issue(eq(7L), anyString())).thenReturn("7|abc");

        Map<String, Object> body = (Map<String, Object>) controller.login("jo@test.com", "secret123").getBody();
        Map<String, Object> user = (Map<String, Object>) body.get("user");
        assertThat(user).containsKeys("id", "name", "email", "emailVerifiedAt", "facebookUserId", "googleUserId", "userType")
                .containsEntry("userType", "Visitor").containsEntry("googleUserId", "g-1")
                .containsEntry("roles", java.util.List.of("editor")).containsEntry("sites", java.util.List.of("htcms"));
        assertThat((Map<String, Object>) user.get("profile")).containsEntry("mobile", "12345")
                .containsEntry("dateOfBirth", "2000-02-03").containsKeys("fatherName", "idCardType", "gender");
        Map<String, Object> token = (Map<String, Object>) body.get("token");
        assertThat(token.get("scope")).isEqualTo(java.util.List.of("*"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void meWrapsTheUserInDataLikeLaravel() {
        when(tokenService.resolveUserId("Bearer 7|abc")).thenReturn(7L);
        when(userRepository.findById(7)).thenReturn(Optional.of(user()));
        Map<String, Object> body = (Map<String, Object>) controller.me("Bearer 7|abc").getBody();
        assertThat(body).containsOnlyKeys("data");
        assertThat((Map<String, Object>) body.get("data")).containsEntry("email", "jo@test.com").doesNotContainKey("profile");
    }

    @Test
    @SuppressWarnings("unchecked")
    void validationErrorsAreFieldListsLikeLaravel() {
        Map<String, Object> login = (Map<String, Object>) controller.login("nope", "123").getBody();
        assertThat(login).containsKeys("email", "password");
        assertThat((java.util.List<String>) login.get("password")).containsExactly("The password must be at least 6 characters.");

        when(userRepository.getUserByEmail("jo@test.com")).thenReturn(Optional.of(user()));
        Map<String, Object> reg = (Map<String, Object>) controller.register("", "jo@test.com", "password123", null).getBody();
        assertThat(reg).containsKeys("name", "email");
        assertThat((java.util.List<String>) reg.get("email")).containsExactly("The email has already been taken.");
    }

    @Test
    @SuppressWarnings("unchecked")
    void registerReturnsTheSameUserShapeAsLogin() {
        when(userRepository.getUserByEmail("new@test.com")).thenReturn(Optional.empty());
        when(encoder.encode(anyString())).thenReturn("ENC_PASS");
        User saved = User.builder().name("Newbie").email("new@test.com").password("ENC_PASS").userType(UserType.Visitor).build();
        saved.setId(99L);
        when(userRepository.save(any(User.class))).thenReturn(saved);
        when(tokenService.issue(eq(99L), anyString())).thenReturn("99|token");

        Map<String, Object> body = (Map<String, Object>) controller.register("Newbie", "new@test.com", "password123", null).getBody();
        // UserResource (camelCase), as login and me answer (QA 2026-12-07; PHP register now does the same).
        assertThat((Map<String, Object>) body.get("user"))
                .containsKeys("id", "name", "email", "userType")
                .doesNotContainKeys("user_type", "created_at")
                .containsEntry("id", 99L);
    }
}
