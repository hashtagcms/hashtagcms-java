package hashtag.cms.api.controller;

import hashtag.cms.api.service.ApiTokenService;
import hashtag.cms.core.config.UserType;
import hashtag.cms.core.model.User;
import hashtag.cms.core.model.UserProfile;
import hashtag.cms.core.repo.jparepos.UserProfileRepository;
import hashtag.cms.core.repo.jparepos.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Token-based API auth — Java counterpart of the PHP {@code Api/AuthController}
 * (Sanctum). Mounted under {@code <cms.api.prefix>/auth} (default {@code /api/auth})
 * and aliased under {@code /api/public/user/v1} and {@code /api/user/v1}.
 * Tokens are issued/verified by {@link ApiTokenService}. {@code me}/{@code logout}/
 * {@code profile} require a valid {@code Bearer <token>} in {@code Authorization}.
 */
@RestController
@RequestMapping({"/auth", "/public/user", "/user"})
public class ApiAuthController {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final ApiTokenService tokenService;
    private final JdbcTemplate jdbcTemplate;

    private final UserProfileRepository userProfileRepository;

    @Autowired
    public ApiAuthController(UserRepository userRepository, PasswordEncoder passwordEncoder,
                            ApiTokenService tokenService, JdbcTemplate jdbcTemplate,
                            @Autowired(required = false) UserProfileRepository userProfileRepository) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.jdbcTemplate = jdbcTemplate;
        this.userProfileRepository = userProfileRepository;
    }

    public ApiAuthController(UserRepository userRepository, PasswordEncoder passwordEncoder,
                            ApiTokenService tokenService, JdbcTemplate jdbcTemplate) {
        this(userRepository, passwordEncoder, tokenService, jdbcTemplate, null);
    }

    /** PHP: {@code AuthController::register} — register a new user and issue an access token. */
    @PostMapping({"/register", "/v1/register"})
    public ResponseEntity<?> register(@RequestParam(required = false) String name,
                                      @RequestParam(required = false) String email,
                                      @RequestParam(required = false) String password,
                                      @RequestParam(name = "password_confirmation", required = false) String passwordConfirmation,
                                      @RequestBody(required = false) Map<String, Object> body,
                                      HttpServletRequest request) {
        String n = resolve(name, "name", body, request);
        String e = resolve(email, "email", body, request);
        String p = resolve(password, "password", body, request);
        String pc = resolve(passwordConfirmation, "password_confirmation", body, request);

        if (n == null || n.isBlank() || e == null || e.isBlank() || p == null || p.length() < 6) {
            return ResponseEntity.status(422).body(Map.of("message", "Name, valid email and a 6+ char password are required."));
        }
        if (pc != null && !p.equals(pc)) {
            return ResponseEntity.status(422).body(Map.of("message", "The password confirmation does not match."));
        }
        if (userRepository.getUserByEmail(e).isPresent()) {
            return ResponseEntity.status(422).body(Map.of("message", "The email has already been taken."));
        }
        User user = User.builder()
                .name(n)
                .email(e.toLowerCase())
                .password(passwordEncoder.encode(p))
                .userType(UserType.Visitor)
                .build();
        user = userRepository.save(user);

        String token = tokenService.issue(user.getId(),
                LocalDateTime.now() + "_register_" + user.getName() + "_" + user.getId());
        return ResponseEntity.ok(Map.of("user", userView(user), "token", Map.of("access_token", token, "scope", "[\"*\"]")));
    }

    public ResponseEntity<?> register(String name, String email, String password, String passwordConfirmation) {
        return register(name, email, password, passwordConfirmation, null, null);
    }

    /** PHP: {@code AuthController::login} — verify credentials, issue an access token. */
    @PostMapping({"/login", "/v1/login"})
    public ResponseEntity<?> login(@RequestParam(required = false) String email,
                                   @RequestParam(required = false) String password,
                                   @RequestBody(required = false) Map<String, Object> body,
                                   HttpServletRequest request) {
        String e = resolve(email, "email", body, request);
        String p = resolve(password, "password", body, request);
        return doLogin(e, p);
    }

    public ResponseEntity<?> login(String email, String password) {
        return doLogin(email, password);
    }

    /** PHP: {@code AuthController::me} / {@code validateToken} — current user for the bearer token. */
    @GetMapping({"/me", "/v1/me", "/v1/validate"})
    public ResponseEntity<?> me(@RequestHeader(value = "Authorization", required = false) String auth) {
        User user = currentUser(auth);
        if (user == null) return unauthorized();
        return ResponseEntity.ok(userView(user));
    }

    /** PHP: {@code AuthController::logout} — revoke the presented token. */
    @PostMapping({"/logout", "/v1/logout"})
    public ResponseEntity<?> logout(@RequestHeader(value = "Authorization", required = false) String auth) {
        tokenService.revoke(auth);
        return ResponseEntity.ok(Map.of("message", "Logged out successfully"));
    }

    /** PHP: {@code AuthController::updateProfile} — update name + user_profiles for the token user. */
    @PostMapping({"/update-profile", "/profile", "/v1/profile"})
    public ResponseEntity<?> updateProfile(@RequestHeader(value = "Authorization", required = false) String auth,
                                           @RequestParam(required = false) String name,
                                           @RequestParam(name = "father_name", required = false) String fatherName,
                                           @RequestParam(name = "mother_name", required = false) String motherName,
                                           @RequestParam(required = false) String mobile,
                                           @RequestParam(name = "date_of_birth", required = false) String dateOfBirth,
                                           @RequestParam(required = false) String gender,
                                           @RequestBody(required = false) Map<String, Object> body,
                                           HttpServletRequest request) {
        User user = currentUser(auth);
        if (user == null) return unauthorized();

        String n = resolve(name, "name", body, request);
        String m = resolve(mobile, "mobile", body, request);
        String fn = resolve(fatherName, "father_name", body, request);
        String mn = resolve(motherName, "mother_name", body, request);
        String dobStr = resolve(dateOfBirth, "date_of_birth", body, request);
        String g = resolve(gender, "gender", body, request);

        if (n == null || n.isBlank() || m == null || m.isBlank()) {
            return ResponseEntity.status(422).body(Map.of("message", "Name and mobile are required."));
        }
        LocalDate dob = parseDate(dobStr);
        java.sql.Date dobSql = dob != null ? java.sql.Date.valueOf(dob) : null;
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        if (userProfileRepository != null) {
            UserProfile profile = userProfileRepository.findByUserIdAndDeletedAtIsNull(user.getId())
                    .orElse(UserProfile.builder().userId(user.getId()).build());
            profile.setFatherName(fn);
            profile.setMotherName(mn);
            profile.setMobile(m);
            profile.setDateOfBirth(dob);
            profile.setGender(g);
            userProfileRepository.save(profile);
        } else {
            Integer existing = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM user_profiles WHERE user_id = ? AND deleted_at IS NULL", Integer.class, user.getId());
            if (existing != null && existing > 0) {
                jdbcTemplate.update("UPDATE user_profiles SET father_name=?, mother_name=?, mobile=?, date_of_birth=?, gender=?, updated_at=? " +
                        "WHERE user_id=? AND deleted_at IS NULL", fn, mn, m, dobSql, g, now, user.getId());
            } else {
                jdbcTemplate.update("INSERT INTO user_profiles (user_id, father_name, mother_name, mobile, date_of_birth, gender, created_at, updated_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?)", user.getId(), fn, mn, m, dobSql, g, now, now);
            }
        }
        jdbcTemplate.update("UPDATE users SET name = ? WHERE id = ?", n, user.getId());
        user.setName(n);
        return ResponseEntity.ok(Map.of("message", "Profile updated successfully", "user", userView(user)));
    }

    private ResponseEntity<?> doLogin(String email, String password) {
        if (email == null || email.isBlank() || password == null || password.length() < 6) {
            return ResponseEntity.status(422).body(Map.of("message", "Email and a 6+ char password are required."));
        }
        Optional<User> found = userRepository.getUserByEmail(email.trim());
        if (found.isEmpty() || found.get().getPassword() == null
                || !passwordEncoder.matches(password, found.get().getPassword())) {
            return ResponseEntity.status(422).body(Map.of("message", "Email or password is incorrect."));
        }
        User user = found.get();
        String token = tokenService.issue(user.getId(),
                LocalDateTime.now() + "_login_" + user.getName() + "_" + user.getId());
        return ResponseEntity.ok(Map.of("user", userView(user), "token", Map.of("access_token", token, "scope", "[\"*\"]")));
    }

    private String resolve(String direct, String key, Map<String, Object> body, HttpServletRequest request) {
        if (direct != null && !direct.isBlank()) return direct.trim();
        if (request != null) {
            String p = request.getParameter(key);
            if (p != null && !p.isBlank()) return p.trim();
        }
        if (body != null && body.containsKey(key) && body.get(key) != null) {
            String v = String.valueOf(body.get(key)).trim();
            if (!v.isBlank()) return v;
        }
        return null;
    }

    private User currentUser(String auth) {
        Long userId = tokenService.resolveUserId(auth);
        return userId == null ? null : userRepository.findById(userId.intValue()).orElse(null);
    }

    private Map<String, Object> userView(User u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", u.getId());
        m.put("name", u.getName());
        m.put("email", u.getEmail());
        m.put("user_type", u.getUserType() != null ? u.getUserType().name() : null);
        return m;
    }

    private ResponseEntity<?> unauthorized() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", "Unauthenticated"));
    }

    private LocalDate parseDate(String s) {
        if (s == null || s.isBlank()) return null;
        try { return LocalDate.parse(s.trim()); } catch (Exception e) { return null; }
    }
}
