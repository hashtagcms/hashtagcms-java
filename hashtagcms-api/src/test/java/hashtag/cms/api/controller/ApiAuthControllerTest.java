package hashtag.cms.api.controller;

import hashtag.cms.api.service.ApiTokenService;
import hashtag.cms.core.config.UserType;
import hashtag.cms.core.model.User;
import hashtag.cms.core.repo.jparepos.UserRepository;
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
        ResponseEntity<?> r = controller.logout("Bearer 7|abc");
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        verify(tokenService).revoke("Bearer 7|abc");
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
}
