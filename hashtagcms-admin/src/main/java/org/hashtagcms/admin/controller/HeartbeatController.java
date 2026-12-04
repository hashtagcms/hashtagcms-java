package org.hashtagcms.admin.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Session heartbeat for the admin panel (PHP parity: the {@code admin.heartbeat}
 * route in {@code routes/web.php}). The admin UI polls {@code GET /admin/heartbeat}
 * every 60s: a {@code 200} means the session is alive, while a {@code 401} tells the
 * client the session has expired (see {@code WebSecurityConfig} — unauthenticated
 * requests to this path get {@code 401} rather than the form-login redirect).
 *
 * <p>Like {@link LoginController} this is a plain {@code @RestController} in the
 * {@code org.hashtagcms.admin.controller} package, so it receives the {@code /admin}
 * prefix and — having no class-level {@code @RequestMapping} — is skipped by the
 * per-module RBAC {@code AdminPermissionInterceptor}. Authentication alone gates it,
 * mirroring the PHP {@code auth:sanctum} middleware.</p>
 */
@RestController
public class HeartbeatController {

    @GetMapping("/heartbeat")
    public Map<String, String> heartbeat() {
        return Map.of("status", "alive");
    }
}
