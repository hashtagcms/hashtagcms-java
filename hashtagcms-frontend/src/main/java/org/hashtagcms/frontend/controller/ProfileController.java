package org.hashtagcms.frontend.controller;

import org.hashtagcms.api.gateway.UserGateway;
import org.hashtagcms.core.security.CustomUserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;

/**
 * Profile update — Java counterpart of the PHP {@code ProfileController::store}
 * (session/local path; the external-API path is out of scope). Guests are bounced to
 * login. Persists the logged-in user's personal info to {@code user_profiles} (upsert)
 * and the display name to {@code users}.
 *
 * <p>The profile <em>page</em> itself (GET /profile) is rendered by the CMS category
 * pipeline (category "profile", requiredLogin) — this controller handles the POST.</p>
 */
@Controller
@RequiredArgsConstructor
public class ProfileController {

    private final UserGateway userGateway;


    /**
     * PHP-parity: {@code ProfileController::index} data — the logged-in user's profile
     * (name/email + user_profiles fields) and gender options, for the profile form.
     * Returns 401 for guests. The profile <em>page</em> shell is CMS-rendered at
     * {@code GET /profile}; this feeds its form.
     */
    @org.springframework.web.bind.annotation.GetMapping("/profile/me")
    @org.springframework.web.bind.annotation.ResponseBody
    public org.springframework.http.ResponseEntity<?> me() {
        Long userId = currentUserId();
        if (userId == null) {
            return org.springframework.http.ResponseEntity.status(401).body(java.util.Map.of("message", "Unauthenticated"));
        }
        return org.springframework.http.ResponseEntity.ok(userGateway.profile(new UserGateway.UserSession(userId, null)));
    }

    @PostMapping("/profile")
    public String store(@RequestParam String name,
                        @RequestParam(name = "father_name", required = false) String fatherName,
                        @RequestParam(name = "mother_name", required = false) String motherName,
                        @RequestParam String mobile,
                        @RequestParam(name = "date_of_birth", required = false) String dateOfBirth,
                        @RequestParam(required = false) String gender,
                        jakarta.servlet.http.HttpServletRequest request,
                        RedirectAttributes ra) {
        Long userId = currentUserId();
        if (userId == null) {
            // Bounce to the localized login page, returning to the localized profile after sign-in.
            String profile = org.hashtagcms.core.web.LangPlatformRedirects.apply(request, "/profile");
            return "redirect:" + org.hashtagcms.core.web.LangPlatformRedirects.apply(request, "/login")
                    + "?redirect=" + request.getContextPath() + profile;
        }
        String profileRedirect = "redirect:" + org.hashtagcms.core.web.LangPlatformRedirects.apply(request, "/profile");
        if (name == null || name.isBlank() || mobile == null || mobile.isBlank()) {
            ra.addFlashAttribute("error", "Name and mobile are required.");
            return profileRedirect;
        }

        LocalDate dob = parseDate(dateOfBirth);
        userGateway.saveProfile(new UserGateway.UserSession(userId, null), new UserGateway.ProfileInput(
                name, fatherName, motherName, mobile, dob != null ? dob.toString() : null, gender));

        ra.addFlashAttribute("success", "Your profile has been saved.");
        return profileRedirect;
    }

    private Long currentUserId() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a == null || !a.isAuthenticated() || a instanceof AnonymousAuthenticationToken) {
            return null;
        }
        if (a.getPrincipal() instanceof CustomUserDetails cud) {
            return cud.getUserId();
        }
        return null;
    }

    /** Lenient date parse (ISO yyyy-MM-dd or common variants); null when blank/unparseable. */
    private LocalDate parseDate(String s) {
        if (s == null || s.isBlank()) return null;
        String v = s.trim();
        for (java.time.format.DateTimeFormatter fmt : new java.time.format.DateTimeFormatter[]{
                java.time.format.DateTimeFormatter.ISO_LOCAL_DATE,
                java.time.format.DateTimeFormatter.ofPattern("yyyy/MM/dd"),
                java.time.format.DateTimeFormatter.ofPattern("dd-MM-yyyy"),
                java.time.format.DateTimeFormatter.ofPattern("MM/dd/yyyy")}) {
            try { return LocalDate.parse(v, fmt); } catch (Exception ignored) { }
        }
        return null;
    }
}
