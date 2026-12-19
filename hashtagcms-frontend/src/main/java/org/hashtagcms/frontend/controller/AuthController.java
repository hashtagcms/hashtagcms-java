package org.hashtagcms.frontend.controller;

import org.hashtagcms.api.gateway.UserGateway;
import org.hashtagcms.support.web.LangPlatformRedirects;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * Frontend registration (Laravel-style). Login itself is handled by Spring
 * Security's form-login filter (see {@code WebSecurityConfig}); logout by its
 * logout filter. This controller handles the register POST and auto-login.
 */
@Slf4j
@Controller
@org.hashtagcms.frontend.config.ConditionalOnFrontendPublicRoutes
@RequiredArgsConstructor
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final UserGateway userGateway;

    private final SecurityContextRepository securityContextRepository = new HttpSessionSecurityContextRepository();

    /** PHP {@code AuthLogic::getRegisterRules()}: name max 255, email max 255, password min 6 and confirmed. */
    static final int MAX_FIELD_LENGTH = 255;
    static final int MIN_PASSWORD_LENGTH = 6;
    /** Same shape as the HTML {@code type=email} check: something@something.tld, no spaces. */
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    /**
     * Public sign-up switch ({@code htcms.security.registration-enabled}, env
     * {@code HTCMS_SECURITY_REGISTRATION_ENABLED}). On by default to match the PHP edition; set it to
     * false on sites where only staff create accounts.
     */
    @Value("${htcms.security.registration-enabled:${HTCMS_SECURITY_REGISTRATION_ENABLED:true}}")
    private boolean registrationEnabled = true;

    @PostMapping("/register")
    public String register(@RequestParam String name,
                           @RequestParam String email,
                           @RequestParam String password,
                           @RequestParam(name = "password_confirmation", required = false) String passwordConfirmation,
                           @RequestParam(required = false) String redirect,
                           HttpServletRequest request,
                           HttpServletResponse response) {
        // Guest-only: an authenticated user has no business registering.
        if (isAuthenticated()) {
            return "redirect:" + postAuthTarget(request, redirect);
        }
        if (!registrationEnabled) {
            org.hashtagcms.support.web.AuthErrors.put(request, "Registration is disabled.");
            return "redirect:" + LangPlatformRedirects.apply(request, "/login?error_code=1");
        }
        name = name == null ? "" : name.trim();
        email = email == null ? "" : email.trim();
        String error = validate(name, email, password, passwordConfirmation);
        if (error == null && userGateway.emailExists(email)) {
            error = "That email is already registered.";
        }
        java.util.Map<String, String> old = new java.util.LinkedHashMap<>();
        old.put("name", name);
        old.put("email", email);
        if (error != null) {
            org.hashtagcms.support.web.AuthErrors.put(request, error, fieldOf(error), old);
            return "redirect:" + LangPlatformRedirects.apply(request, "/register?error_code=1");
        }
        try {
            userGateway.register(name, email, password);
        } catch (IllegalStateException | IllegalArgumentException e) {
            // In api mode the API checks the email (and its own rules) when registering.
            org.hashtagcms.support.web.AuthErrors.put(request, e.getMessage(), "email", old);
            return "redirect:" + LangPlatformRedirects.apply(request, "/register?error_code=1");
        }
        try {
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(email, password));
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);
            request.getSession(true);   // ensure a session exists...
            request.changeSessionId();  // ...then rotate its id (session-fixation protection)
            securityContextRepository.saveContext(context, request, response);
        } catch (AuthenticationException ex) {
            return "redirect:" + LangPlatformRedirects.apply(request, "/login");
        }
        return "redirect:" + postAuthTarget(request, redirect);
    }

    /** The form field a {@link #validate} message is about (PHP shows it under that field). */
    static String fieldOf(String error) {
        String e = error == null ? "" : error.toLowerCase(java.util.Locale.ROOT);
        if (e.contains("password")) return "password";
        if (e.contains("name") && !e.contains("email")) return "name";
        return "email";
    }

    /** Returns the first validation error, or null when the input is acceptable. */
    static String validate(String name, String email, String password, String passwordConfirmation) {
        if (name.isEmpty() || name.length() > MAX_FIELD_LENGTH) {
            return "Please enter your name (up to " + MAX_FIELD_LENGTH + " characters).";
        }
        if (email.length() > MAX_FIELD_LENGTH || !EMAIL.matcher(email).matches()) {
            return "Please enter a valid email address.";
        }
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            return "Password must be at least " + MIN_PASSWORD_LENGTH + " characters.";
        }
        if (passwordConfirmation == null || !password.equals(passwordConfirmation)) {
            return "Passwords do not match.";
        }
        return null;
    }

    private boolean isAuthenticated() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        return a != null && a.isAuthenticated() && !(a instanceof AnonymousAuthenticationToken);
    }

    /**
     * Post-auth target: honour a safe app-relative {@code redirect} (already the localized
     * intended URL) when present, else go to the home page keeping the request's
     * lang/platform prefix. Only same-app relative redirects are allowed (open-redirect guard).
     */
    private static String postAuthTarget(HttpServletRequest request, String redirect) {
        if (org.hashtagcms.support.web.SafeRedirects.isSafeRelative(redirect)) {
            return redirect;
        }
        return LangPlatformRedirects.apply(request, "/");
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
