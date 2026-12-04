package org.hashtagcms.admin.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashSet;
import java.util.Set;

/**
 * Admin auth helpers served under the admin prefix (e.g. {@code /admin/get-user-rights}).
 *
 * <p>Sign-in is handled by Spring Security's form login on {@code /login} and public
 * sign-up by the frontend {@code AuthController} on {@code /register}. This controller
 * used to also expose JSON {@code /admin/register} and {@code /admin/login} endpoints;
 * they were removed because {@code /admin/login} was never reached (form login owns
 * {@code POST /login} paths) and {@code /admin/register} let any staff user create
 * accounts without the RBAC check, since this controller has no module mapping.</p>
 */
@RestController
public class LoginController {

    @Autowired
    private org.hashtagcms.admin.service.ViewRenderer viewRenderer;

    @GetMapping("/get-user-rights")
    public ResponseEntity<Set<String>> getUser() {
        return ResponseEntity.ok(new HashSet<>(viewRenderer.currentUserRights()));
    }
}
