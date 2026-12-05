package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.baseoperations.UserOperations;
import org.hashtagcms.admin.service.PermissionService;
import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.core.model.Site;
import org.hashtagcms.core.repo.jparepos.SiteRepository;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Default {@code /ajax} admin controller — the Java counterpart of the PHP
 * {@code AjaxController}. Registered as an overridable default bean in
 * {@code AdminAutoConfiguration}.
 */
@HashtagAdminController
@RequestMapping("/ajax")
public class AjaxController {

    private final ApplicationContext applicationContext;
    private final PermissionService permissionService;
    private final UserOperations userOperations;
    private final SiteRepository siteRepository;

    public AjaxController(ApplicationContext applicationContext,
                         PermissionService permissionService,
                         UserOperations userOperations,
                         SiteRepository siteRepository) {
        this.applicationContext = applicationContext;
        this.permissionService = permissionService;
        this.userOperations = userOperations;
        this.siteRepository = siteRepository;
    }

    /** PHP: {@code htcms_set_language_id_for_admin} — set the admin language in session. */
    @GetMapping("/setLanguage/{langId}")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> setLanguage(@PathVariable("langId") Long langId, HttpSession session) {
        session.setAttribute("lang_id", langId);
        session.setAttribute("admin_language_id", langId);
        return ResponseEntity.ok(Map.of("success", true, "langId", langId));
    }

    /**
     * PHP: {@code htcms_set_siteId_for_admin} — set the active admin site in session.
     * PHP-parity: {@code AjaxController::setSiteId} checks {@code Site::getSupportedSitesForUser}
     * before switching; a super-admin may switch to any site, everyone else only to a
     * site they're granted (the {@code site_user} pivot). Without this, any logged-in
     * Staff user could set {@code admin_site_id} to a site they have no access to.
     */
    @GetMapping("/setSiteId/{siteId}")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> setSiteId(@PathVariable("siteId") Long siteId, HttpSession session) {
        Long userId = userOperations.getUserId();
        if (userId != null && !userOperations.isSuperAdmin()) {
            boolean hasAccess = siteRepository.findSitesByUserId(userId).stream()
                    .map(Site::getId)
                    .anyMatch(siteId::equals);
            if (!hasAccess) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN)
                        .body(Map.of("error", true, "message", "You do not have access to this site."));
            }
        }
        session.setAttribute("admin_site_id", siteId);
        return ResponseEntity.ok(Map.of("success", true, "siteId", siteId));
    }

    /**
     * PHP-parity: {@code AjaxController::getInfo($model, $id)} — after a read-policy
     * check for {@code model}, dispatch to that model's admin controller
     * ({@code <model>Controller}) and return its {@code getById($id)} result
     * ({@code {"results": <record>}}). Mirrors the PHP behaviour of resolving the
     * controller by convention and delegating, so overriding a model's controller
     * automatically changes what {@code getInfo} returns for it. No read permission answers 403 and an unknown
     * model 404, as in PHP.
     */
    @GetMapping({"/getInfo/{model}/{id}", "/getInfo/{model}"})
    @ResponseBody
    public ResponseEntity<Map<String, Object>> getInfo(@PathVariable("model") String model,
                                                       @PathVariable(value = "id", required = false) Long id) {
        if (model == null || model.isBlank()) {
            return ResponseEntity.status(404).body(Map.of("error", true, "message", "Controller not found."));
        }

        // Read policy, keyed by the model/module name (PHP: checkPolicy('read', null, $model)).
        Long userId = userOperations != null ? userOperations.getUserId() : null;
        if (!permissionService.canAccess(userId, model)) {
            return ResponseEntity.status(403).body(Map.of("error", true, "message", "Sorry! You don't have permission to read"));
        }

        // Resolve the model's admin controller by convention: "<model>Controller".
        String beanName = Character.toLowerCase(model.charAt(0)) + model.substring(1) + "Controller";
        Object controller;
        try {
            controller = applicationContext.getBean(beanName);
        } catch (NoSuchBeanDefinitionException e) {
            return ResponseEntity.status(404).body(Map.of("error", true, "message", "Controller not found."));
        }

        if (!(controller instanceof BaseController<?, ?> base)) {
            return ResponseEntity.status(404).body(Map.of("error", true, "message", "Controller not found."));
        }

        return ResponseEntity.ok(base.getByIdData(id));
    }
}
