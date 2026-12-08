package org.hashtagcms.admin.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.hashtagcms.api.gateway.UserGateway.PasswordResetResult;
import org.hashtagcms.core.config.UserType;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.hashtagcms.core.security.PasswordResetTokens;
import org.hashtagcms.support.mail.PasswordResetMailer;
import org.hashtagcms.support.security.CmsPrincipal;
import org.hashtagcms.support.web.AuthErrors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * The admin panel's own sign-in pages, under the admin prefix, so an admin-only server needs no website:
 *
 * <ul>
 *   <li>{@code GET  <prefix>/login}: the sign-in form (it posts to {@code <prefix>/login}, handled by the admin
 *       security chain, staff only)</li>
 *   <li>{@code GET  <prefix>/password/forgot}, {@code POST <prefix>/password/email}: ask for a reset link</li>
 *   <li>{@code GET  <prefix>/password/reset/{token}}, {@code POST <prefix>/password/reset}: set a new password</li>
 * </ul>
 *
 * <p>The answer to a reset request is the same whether or not the e-mail belongs to a staff account, so the form does
 * not tell anyone which e-mails exist. Links are only sent to staff accounts. The website's rate limits apply (the
 * paths end in {@code /login}, {@code /password/email} and {@code /password/reset}).</p>
 */
@Controller("adminAuthController")
public class AdminAuthController {

    /** Same words as the website's reset form. */
    static final String RESET_LINK_MAYBE_SENT =
            "If that e-mail address is registered, we have e-mailed a password reset link.";
    static final String FAILED = "These credentials do not match our records.";
    static final String DENIED = "This account can't sign in to the admin panel.";

    private final UserRepository userRepository;
    private final PasswordResetTokens resetTokens;
    private final PasswordResetMailer mailer;

    @Value("${htcms.admin.prefix:/admin}")
    private String adminPrefix = "/admin";

    @Value("${htcms.frontend.site-name:HashtagCMS}")
    private String siteName = "HashtagCMS";

    public AdminAuthController(UserRepository userRepository, JdbcTemplate jdbcTemplate, PasswordEncoder passwordEncoder,
                               PasswordResetMailer mailer,
                               @Value("${htcms.security.password-reset.expire-minutes:60}") long expireMinutes) {
        this.userRepository = userRepository;
        this.resetTokens = new PasswordResetTokens(userRepository, jdbcTemplate, passwordEncoder, expireMinutes);
        this.mailer = mailer;
    }

    @GetMapping("/login")
    public String login(@RequestParam(name = "error_code", required = false) String errorCode,
                        @RequestParam(required = false) String denied,
                        @RequestParam(required = false) String logout,
                        @RequestParam(required = false) String redirect,
                        HttpServletRequest request, Model model) {
        if (signedInStaff()) {
            return "redirect:" + prefix() + "/dashboard";
        }
        String error = AuthErrors.take(request);
        if (denied != null) {
            error = DENIED;
        } else if (errorCode != null && error == null) {
            error = FAILED;
        }
        if (error != null) model.addAttribute("error", error);
        if (logout != null) model.addAttribute("status", "You have been signed out.");
        model.addAttribute("redirect", redirect);
        return page("login", model);
    }

    @GetMapping("/password/forgot")
    public String forgot(Model model) {
        if (signedInStaff()) return "redirect:" + prefix() + "/dashboard";
        return page("forgot", model);
    }

    @PostMapping("/password/email")
    public String sendLink(@RequestParam(required = false) String email, HttpServletRequest request,
                           RedirectAttributes ra) {
        if (email == null || email.isBlank() || !email.trim().matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            ra.addFlashAttribute("error", "Please enter a valid e-mail address.");
            return "redirect:" + prefix() + "/password/forgot";
        }
        String address = email.trim();
        // Staff only, and the same answer either way.
        userRepository.getUserByEmail(address)
                .filter(u -> u.getUserType() == UserType.Staff)
                .ifPresent(u -> mailer.sendLater(address, resetTokens.create(u), requestBase(request),
                        prefix() + "/password/reset/"));
        ra.addFlashAttribute("status", RESET_LINK_MAYBE_SENT);
        return "redirect:" + prefix() + "/password/forgot";
    }

    @GetMapping("/password/reset/{token}")
    public String resetForm(@PathVariable String token, @RequestParam(required = false) String email, Model model) {
        if (signedInStaff()) return "redirect:" + prefix() + "/dashboard";
        model.addAttribute("token", token);
        model.addAttribute("email", email != null ? email : "");
        return page("reset", model);
    }

    @PostMapping("/password/reset")
    public String reset(@RequestParam(required = false) String token,
                        @RequestParam(required = false) String email,
                        @RequestParam(required = false) String password,
                        @RequestParam(name = "password_confirmation", required = false) String confirmation,
                        RedirectAttributes ra) {
        String backToForm = "redirect:" + prefix() + "/password/reset/" + (token != null ? enc(token) : "")
                + (email != null ? "?email=" + enc(email) : "");
        if (token == null || token.isBlank() || email == null || email.isBlank()
                || password == null || password.length() < 6) {
            ra.addFlashAttribute("error", "Please provide a valid e-mail and a password of at least 6 characters.");
            return backToForm;
        }
        if (!password.equals(confirmation)) {
            ra.addFlashAttribute("error", "Passwords do not match.");
            return backToForm;
        }
        PasswordResetResult result = resetTokens.reset(email.trim(), token, password);
        switch (result) {
            case SUCCESS:
                ra.addFlashAttribute("status", "Your password has been reset. You can now sign in.");
                return "redirect:" + prefix() + "/login";
            case EXPIRED:
                ra.addFlashAttribute("error", "This password reset link has expired. Please request a new one.");
                return "redirect:" + prefix() + "/password/forgot";
            default: // INVALID_USER is answered like a bad token, so the form does not reveal registered e-mails
                ra.addFlashAttribute("error", "This password reset token is invalid.");
                return backToForm;
        }
    }

    private String page(String mode, Model model) {
        model.addAttribute("mode", mode);
        model.addAttribute("adminPrefix", prefix());
        model.addAttribute("siteName", siteName);
        return "views/be/modern/auth/index";
    }

    private String prefix() {
        String s = adminPrefix == null || adminPrefix.isBlank() ? "/admin" : adminPrefix.trim();
        if (!s.startsWith("/")) s = "/" + s;
        while (s.length() > 1 && s.endsWith("/")) s = s.substring(0, s.length() - 1);
        return s;
    }

    private static boolean signedInStaff() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        return a != null && a.isAuthenticated() && a.getPrincipal() instanceof CmsPrincipal p && p.isStaff();
    }

    /** The request's own base URL; the mailer uses it only on localhost when no base URL is configured. */
    private static String requestBase(HttpServletRequest request) {
        String scheme = request.getScheme();
        int port = request.getServerPort();
        boolean defaultPort = ("http".equals(scheme) && port == 80) || ("https".equals(scheme) && port == 443);
        return scheme + "://" + request.getServerName() + (defaultPort ? "" : ":" + port) + request.getContextPath();
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
