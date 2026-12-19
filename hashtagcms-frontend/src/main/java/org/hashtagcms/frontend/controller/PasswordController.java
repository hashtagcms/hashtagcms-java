package org.hashtagcms.frontend.controller;

import org.hashtagcms.support.web.LangPlatformRedirects;
import org.hashtagcms.frontend.service.PasswordResetService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Password-reset flow — Java counterpart of the PHP {@code PasswordController} (the
 * Laravel forgot/reset screens). Guest-only, matching PHP's {@code guest} middleware.
 *
 * <ul>
 *   <li>{@code GET  /password/reset}          — forgot-password form (enter e-mail)</li>
 *   <li>{@code POST /password/email}          — send the reset link</li>
 *   <li>{@code GET  /password/reset/{token}}  — reset form (new password)</li>
 *   <li>{@code POST /password/reset}          — apply the new password</li>
 * </ul>
 */
@Controller
@org.hashtagcms.frontend.config.ConditionalOnFrontendPublicRoutes
@RequiredArgsConstructor
public class PasswordController {

    private final PasswordResetService passwordResetService;
    private final org.springframework.security.authentication.AuthenticationManager authenticationManager;

    private final org.springframework.security.web.context.SecurityContextRepository securityContextRepository =
            new org.springframework.security.web.context.HttpSessionSecurityContextRepository();

    /**
     * The answer to a reset request, whether or not an account uses the e-mail (PHP's
     * {@code PasswordController::RESET_LINK_MAYBE_SENT}).
     */
    public static final String RESET_LINK_MAYBE_SENT =
            "If that e-mail address is registered, we have e-mailed a password reset link.";

    /** PHP: {@code password.request} — the forgot-password form. */
    @GetMapping("/password/reset")
    public String showRequestForm(Model model, HttpServletRequest request) {
        if (isAuthenticated()) return "redirect:" + LangPlatformRedirects.apply(request, "/");
        // PHP renders the site's "password" category in the theme (its reset-email module), not a standalone page
        // (QA 2026-12-07, J7). The status/error flash shows in the theme's message banner.
        if (themedPasswordPage) {
            return "forward:" + LangPlatformRedirects.apply(request, "/password");
        }
        return "forgot-password";
    }

    /** Off only for a frontend without the seeded "password" category; then the standalone page is used. */
    @org.springframework.beans.factory.annotation.Value("${htcms.frontend.themed-password-page:true}")
    private boolean themedPasswordPage = true;

    /** PHP: {@code password.email} — validate the e-mail and send a reset link. */
    @PostMapping("/password/email")
    public String sendResetLinkEmail(@RequestParam(required = false) String email,
                                     HttpServletRequest request,
                                     RedirectAttributes ra) {
        if (isAuthenticated()) return "redirect:" + LangPlatformRedirects.apply(request, "/");
        String backToRequest = "redirect:" + LangPlatformRedirects.apply(request, "/password/reset");
        if (email == null || email.isBlank() || !email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            // PHP: back with the error under the email field and the typed value kept.
            ra.addFlashAttribute("errors", java.util.Map.of("email", java.util.List.of("Please enter a valid e-mail address.")));
            ra.addFlashAttribute("old", java.util.Map.of("email", email == null ? "" : email));
            return backToRequest;
        }
        // No token means no account uses the e-mail. The answer is the same either way, so the form does not tell a
        // stranger which e-mails are registered (as in PHP).
        String token = passwordResetService.createToken(email);
        if (token != null) {
            passwordResetService.sendResetLink(email, token, baseUrl(request));
        }
        // PHP: back()->with('status', ...), shown in the form's card.
        ra.addFlashAttribute("status", RESET_LINK_MAYBE_SENT);
        return backToRequest;
    }

    /** PHP: {@code password.reset} — the reset form for a given token. */
    @GetMapping("/password/reset/{token}")
    public String showResetForm(@PathVariable String token,
                                @RequestParam(required = false) String email,
                                Model model, HttpServletRequest request) {
        if (isAuthenticated()) return "redirect:" + LangPlatformRedirects.apply(request, "/");
        model.addAttribute("token", token);
        model.addAttribute("email", email != null ? email : "");
        return "reset-password";
    }

    /** PHP: {@code password.update} — validate and apply the new password. */
    @PostMapping("/password/reset")
    public String update(@RequestParam(required = false) String token,
                         @RequestParam(required = false) String email,
                         @RequestParam(required = false) String password,
                         @RequestParam(name = "password_confirmation", required = false) String passwordConfirmation,
                         HttpServletRequest request,
                         jakarta.servlet.http.HttpServletResponse response,
                         RedirectAttributes ra) {
        if (isAuthenticated()) return "redirect:" + LangPlatformRedirects.apply(request, "/");

        String backToForm = "redirect:" + LangPlatformRedirects.apply(request,
                "/password/reset/" + (token != null ? token : "")
                + (email != null ? "?email=" + java.net.URLEncoder.encode(email, java.nio.charset.StandardCharsets.UTF_8) : ""));

        if (token == null || token.isBlank() || email == null || email.isBlank()
                || password == null || password.length() < 6) {
            ra.addFlashAttribute("error", "Please provide a valid e-mail and a password of at least 6 characters.");
            return backToForm;
        }
        if (!password.equals(passwordConfirmation)) {
            ra.addFlashAttribute("error", "Passwords do not match.");
            return backToForm;
        }

        PasswordResetService.ResetResult result = passwordResetService.reset(email, token, password);
        switch (result) {
            case SUCCESS:
                // PHP resetPassword(): the user is signed in and sent home with the message in the page banner.
                if (signIn(email, password, request, response)) {
                    ra.addFlashAttribute(org.hashtagcms.frontend.render.PageRenderer.CMS_MESSAGE, "Your password has been reset!");
                    return "redirect:" + LangPlatformRedirects.apply(request, "/");
                }
                ra.addFlashAttribute("status", "Your password has been reset! You can now sign in.");
                return "redirect:" + LangPlatformRedirects.apply(request, "/login");
            case EXPIRED:
                ra.addFlashAttribute("error", "This password reset link has expired. Please request a new one.");
                return "redirect:" + LangPlatformRedirects.apply(request, "/password/reset");
            case INVALID_USER: // answered like a bad token, so the form does not reveal registered e-mails
            case INVALID_TOKEN:
            default:
                ra.addFlashAttribute("error", "This password reset token is invalid.");
                return backToForm;
        }
    }

    /** Signs the user in with the new password, in a fresh session id; false if that fails. */
    boolean signIn(String email, String password, HttpServletRequest request, jakarta.servlet.http.HttpServletResponse response) {
        try {
            Authentication authentication = authenticationManager.authenticate(
                    new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(email, password));
            org.springframework.security.core.context.SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);
            request.getSession(true);
            request.changeSessionId(); // session-fixation protection
            securityContextRepository.saveContext(context, request, response);
            return true;
        } catch (org.springframework.security.core.AuthenticationException e) {
            return false;
        }
    }

    private boolean isAuthenticated() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        return a != null && a.isAuthenticated() && !(a instanceof AnonymousAuthenticationToken);
    }

    /** scheme://host[:port]/contextPath */
    private String baseUrl(HttpServletRequest request) {
        String scheme = request.getScheme();
        String host = request.getServerName();
        int port = request.getServerPort();
        boolean defaultPort = ("http".equals(scheme) && port == 80) || ("https".equals(scheme) && port == 443);
        StringBuilder sb = new StringBuilder(scheme).append("://").append(host);
        if (!defaultPort) sb.append(':').append(port);
        sb.append(request.getContextPath());
        return sb.toString();
    }
}
