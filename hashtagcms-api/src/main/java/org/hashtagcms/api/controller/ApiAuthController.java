package org.hashtagcms.api.controller;

import org.hashtagcms.api.config.ApiProperties;
import org.hashtagcms.api.service.ApiTokenService;
import org.hashtagcms.core.config.UserType;
import org.hashtagcms.core.model.User;
import org.hashtagcms.core.model.UserProfile;
import org.hashtagcms.core.repo.jparepos.UserProfileRepository;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.hashtagcms.support.util.PublicFormRules;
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
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Token-based API auth — Java counterpart of the PHP {@code Api/AuthController}
 * (Sanctum). Same paths as PHP: {@code <route-prefix>/public/user/v1/register|login} and
 * {@code <route-prefix>/user/v1/me|validate|profile|logout} (default prefix {@code /api/hashtagcms}).
 * Tokens are issued/verified by {@link ApiTokenService}. {@code me}/{@code logout}/
 * {@code profile} require a valid {@code Bearer <token>} in {@code Authorization}.
 */
@RestController
@org.hashtagcms.api.config.ConditionalOnApiRoutes
public class ApiAuthController {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final ApiTokenService tokenService;
    private final JdbcTemplate jdbcTemplate;

    private final UserProfileRepository userProfileRepository;

    /** Login-session lifetime + format (PHP: login_session / login_session_expiry_format). */
    private ApiProperties apiProperties = new ApiProperties();

    @Autowired(required = false)
    public void setApiProperties(ApiProperties apiProperties) {
        if (apiProperties != null) this.apiProperties = apiProperties;
    }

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
    @PostMapping("/public/user/v1/register")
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

        // PHP getApiRegisterRules(): name required|max:255, email required|email|max:255|unique, password required|min:6.
        Map<String, List<String>> errors = new LinkedHashMap<>();
        requiredMax(errors, "name", n, 255);
        emailRule(errors, e);
        passwordRule(errors, p);
        if (!errors.containsKey("password") && pc != null && !p.equals(pc)) {
            addError(errors, "password", "The password confirmation does not match.");
        }
        if (!errors.containsKey("email") && userRepository.getUserByEmail(e).isPresent()) {
            addError(errors, "email", "The email has already been taken.");
        }
        if (!errors.isEmpty()) return ResponseEntity.status(422).body(errors);
        User user = User.builder()
                .name(n)
                .email(e.toLowerCase())
                .password(passwordEncoder.encode(p))
                .userType(UserType.Visitor)
                .build();
        user = userRepository.save(user);

        String token = tokenService.issue(user.getId(),
                LocalDateTime.now() + "_register_" + user.getName() + "_" + user.getId());
        // The same user shape (UserResource, camelCase) as login and me (PHP parity, QA 2026-12-07).
        return ResponseEntity.ok(Map.of("user", userResource(user), "token", tokenPayload(token)));
    }

    public ResponseEntity<?> register(String name, String email, String password, String passwordConfirmation) {
        return register(name, email, password, passwordConfirmation, null, null);
    }

    /** PHP: {@code AuthController::login} — verify credentials, issue an access token. */
    @PostMapping("/public/user/v1/login")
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

    /**
     * PHP: {@code AuthController::me} / {@code validateToken} — current user for the bearer token. PHP returns a
     * bare {@code UserResource}, which Laravel wraps in {@code {"data": ...}}; this does the same.
     */
    @GetMapping({"/user/v1/me", "/user/v1/validate"})
    public ResponseEntity<?> me(@RequestHeader(value = "Authorization", required = false) String auth) {
        User user = currentUser(auth);
        if (user == null) return unauthorized();
        return ResponseEntity.ok(Map.of("data", userResource(user)));
    }

    /** PHP: {@code AuthController::logout} — revoke the presented token. */
    @PostMapping("/user/v1/logout")
    public ResponseEntity<?> logout(@RequestHeader(value = "Authorization", required = false) String auth) {
        // PHP: auth:sanctum — no valid token, no logout (401).
        if (currentUser(auth) == null) return unauthorized();
        tokenService.revoke(auth);
        return ResponseEntity.ok(Map.of("message", "Logged out successfully"));
    }

    /** PHP: {@code AuthController::updateProfile} — update name + user_profiles for the token user. */
    @PostMapping("/user/v1/profile")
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

        // PHP rules: name required|max:130, father/mother name max:255, mobile required|max:50, gender max:20.
        Map<String, List<String>> errors = new LinkedHashMap<>();
        requiredMax(errors, "name", n, 130);
        optionalMax(errors, "father_name", fn, 255);
        optionalMax(errors, "mother_name", mn, 255);
        requiredMax(errors, "mobile", m, 50);
        optionalMax(errors, "gender", g, 20);
        if (!errors.isEmpty()) return ResponseEntity.status(422).body(errors);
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
        return ResponseEntity.ok(Map.of("message", "Profile updated successfully", "user", userResource(user)));
    }

    private ResponseEntity<?> doLogin(String email, String password) {
        // PHP rules: email required|email|max:255, password required|min:6.
        Map<String, List<String>> errors = new LinkedHashMap<>();
        emailRule(errors, email);
        passwordRule(errors, password);
        if (!errors.isEmpty()) return ResponseEntity.status(422).body(errors);
        Optional<User> found = userRepository.getUserByEmail(email.trim());
        if (found.isEmpty() || found.get().getPassword() == null
                || !passwordEncoder.matches(password, found.get().getPassword())) {
            return ResponseEntity.status(422).body(Map.of("message", "Email or password is incorrect."));
        }
        User user = found.get();
        String token = tokenService.issue(user.getId(),
                LocalDateTime.now() + "_login_" + user.getName() + "_" + user.getId());
        return ResponseEntity.ok(Map.of("user", userResource(user), "token", tokenPayload(token)));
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

    private static final DateTimeFormatter DB_DATETIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter MODEL_DATETIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSSSS'Z'");

    /**
     * PHP {@code UserResource}: id, name, email, emailVerifiedAt, facebookUserId, googleUserId, userType, roles
     * (names), sites (contexts) and, when the user has one, profile.
     */
    Map<String, Object> userResource(User u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", u.getId());
        m.put("name", u.getName());
        m.put("email", u.getEmail());
        m.put("emailVerifiedAt", u.getEmailVerifiedAt() == null ? null
                : DB_DATETIME.format(u.getEmailVerifiedAt().toInstant().atZone(java.time.ZoneId.systemDefault())));
        m.put("facebookUserId", u.getFacebookUserId());
        m.put("googleUserId", u.getGoogleUserId());
        m.put("userType", u.getUserType() != null ? u.getUserType().name() : null);
        m.put("roles", u.getRoles() == null ? List.of()
                : u.getRoles().stream().map(r -> r.getName()).toList());
        m.put("sites", u.getSites() == null ? List.of()
                : u.getSites().stream().map(s -> s.getContext()).toList());
        UserProfile profile = userProfileRepository == null || u.getId() == null ? null
                : userProfileRepository.findByUserIdAndDeletedAtIsNull(u.getId()).orElse(null);
        if (profile != null) {
            Map<String, Object> p = new LinkedHashMap<>();
            p.put("fatherName", profile.getFatherName());
            p.put("motherName", profile.getMotherName());
            p.put("idCardType", profile.getIdCardType());
            p.put("idCardNumber", profile.getIdCardNumber());
            p.put("mobile", profile.getMobile());
            p.put("dateOfBirth", profile.getDateOfBirth() != null ? profile.getDateOfBirth().toString() : null);
            p.put("gender", profile.getGender());
            m.put("profile", p);
        }
        return m;
    }

    /** PHP register returns the new Eloquent model: its fillable fields and timestamps, password hidden. */
    Map<String, Object> registeredUser(User u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", u.getName());
        m.put("email", u.getEmail());
        m.put("user_type", u.getUserType() != null ? u.getUserType().name() : null);
        m.put("updated_at", modelDate(u.getUpdatedAt()));
        m.put("created_at", modelDate(u.getCreatedAt()));
        m.put("id", u.getId());
        return m;
    }

    private static String modelDate(java.util.Date d) {
        return d == null ? null : MODEL_DATETIME.format(d.toInstant().atZone(ZoneOffset.UTC));
    }

    private static void emailRule(Map<String, List<String>> errors, String email) {
        if (email == null || email.isBlank()) {
            addError(errors, "email", "The email field is required.");
        } else if (email.length() > 255) {
            addError(errors, "email", "The email may not be greater than 255 characters.");
        } else if (!PublicFormRules.isValidEmail(email)) {
            addError(errors, "email", "The email must be a valid email address.");
        }
    }

    private static void passwordRule(Map<String, List<String>> errors, String password) {
        if (password == null || password.isEmpty()) {
            addError(errors, "password", "The password field is required.");
        } else if (password.length() < 6) {
            addError(errors, "password", "The password must be at least 6 characters.");
        }
    }

    private static void requiredMax(Map<String, List<String>> errors, String field, String value, int max) {
        if (value == null || value.isBlank()) {
            addError(errors, field, "The " + field.replace('_', ' ') + " field is required.");
        } else {
            optionalMax(errors, field, value, max);
        }
    }

    private static void optionalMax(Map<String, List<String>> errors, String field, String value, int max) {
        if (value != null && value.length() > max) {
            addError(errors, field, "The " + field.replace('_', ' ') + " may not be greater than " + max + " characters.");
        }
    }

    private static void addError(Map<String, List<String>> errors, String field, String message) {
        errors.computeIfAbsent(field, k -> new ArrayList<>()).add(message);
    }

    private ResponseEntity<?> unauthorized() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", "Unauthenticated."));
    }

    private LocalDate parseDate(String s) {
        if (s == null || s.isBlank()) return null;
        try { return LocalDate.parse(s.trim()); } catch (Exception e) { return null; }
    }

    /**
     * PHP: {@code AuthController::createAccessToken} — the token block of the auth response:
     * {@code access_token}, {@code scope} and {@code expires_at} (issue time plus
     * {@code htcms.api.login-session}, formatted with {@code htcms.api.login-session-expiry-format}).
     */
    Map<String, Object> tokenPayload(String token) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("access_token", token);
        m.put("scope", List.of("*"));
        m.put("expires_at", expiresAt(ZonedDateTime.now(ZoneOffset.UTC)));
        return m;
    }

    private static final Pattern SESSION_PART = Pattern.compile(
            "([+-])?\\s*(\\d+)\\s*(second|sec|minute|min|hour|day|week|month|year)s?", Pattern.CASE_INSENSITIVE);

    /** Applies a PHP {@code strtotime}-style relative lifetime (e.g. {@code + 1 year}, {@code +30 days}). */
    String expiresAt(ZonedDateTime issuedAt) {
        ZonedDateTime t = issuedAt;
        String session = apiProperties.getLoginSession();
        Matcher m = SESSION_PART.matcher(session != null ? session : "");
        boolean matched = false;
        while (m.find()) {
            matched = true;
            long n = Long.parseLong(m.group(2)) * ("-".equals(m.group(1)) ? -1 : 1);
            t = switch (m.group(3).toLowerCase()) {
                case "second", "sec" -> t.plusSeconds(n);
                case "minute", "min" -> t.plusMinutes(n);
                case "hour" -> t.plusHours(n);
                case "day" -> t.plusDays(n);
                case "week" -> t.plusWeeks(n);
                case "month" -> t.plusMonths(n);
                default -> t.plusYears(n);
            };
        }
        if (!matched) t = issuedAt.plusYears(1);
        String fmt = apiProperties.getLoginSessionExpiryFormat();
        DateTimeFormatter f;
        try {
            f = DateTimeFormatter.ofPattern(fmt != null && !fmt.isBlank() ? fmt : "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'");
        } catch (IllegalArgumentException e) {
            f = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'");
        }
        return t.format(f);
    }
}
