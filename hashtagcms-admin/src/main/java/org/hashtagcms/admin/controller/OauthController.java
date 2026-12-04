package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.baseoperations.UserOperations;
import org.hashtagcms.admin.service.PermissionService;
import org.hashtagcms.admin.service.ViewRenderer;
import org.hashtagcms.common.web.HashtagAdminController;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.HashMap;
import java.util.Map;

/**
 * Default {@code /oauth} admin controller — Java counterpart of the PHP
 * {@code OauthController}. Renders the OAuth settings page after an edit-policy check.
 * Registered as an overridable default bean in {@code AdminAutoConfiguration}.
 */
@HashtagAdminController
@RequestMapping("/oauth")
public class OauthController {

    private final ViewRenderer viewRenderer;
    private final PermissionService permissionService;
    private final UserOperations userOperations;

    public OauthController(ViewRenderer viewRenderer,
                          PermissionService permissionService,
                          UserOperations userOperations) {
        this.viewRenderer = viewRenderer;
        this.permissionService = permissionService;
        this.userOperations = userOperations;
    }

    /** PHP: {@code OauthController::index} — edit-gated, renders {@code oauth/index}. */
    @GetMapping({"", "/"})
    public String index(Model model) {
        Long userId = userOperations != null ? userOperations.getUserId() : null;
        if (!permissionService.can(userId, "oauth", "edit")) {
            Map<String, Object> err = new HashMap<>();
            err.put("moduleName", "OAuth");
            err.put("title", "Access Denied");
            err.put("message", "Sorry! You don't have permission to write");
            return viewRenderer.render(viewRenderer.view("common/error"), err, model);
        }
        Map<String, Object> viewData = new HashMap<>();
        viewData.put("controllerName", "oauth");
        viewData.put("moduleName", "OAuth");
        return viewRenderer.render(viewRenderer.view("oauth/index"), viewData, model);
    }
}
