package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.service.ViewRenderer;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.hashtagcms.common.web.HashtagAdminController;
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.HashMap;
import java.util.Map;

/**
 * Default {@code /localization} admin controller.
 * Registered as an overridable default bean in {@code AdminAutoConfiguration}.
 */
@HashtagAdminController
@RequestMapping("/localization")
public class LocalizationController {

    private final ViewRenderer viewRenderer;

    public LocalizationController(ViewRenderer viewRenderer) {
        this.viewRenderer = viewRenderer;
    }

    @GetMapping({"", "/"})
    public String index(Model model) {
        Map<String, Object> viewData = new HashMap<>();
        // Group-landing page: render the child-module grid for this module
        // (mirrors PHP's request()->module_info driving common.index).
        viewData.put("controllerName", "localization");
        return viewRenderer.render(viewRenderer.view("common/index"), viewData, model);
    }

    /** Nothing to add or edit here: back to the module (PHP parity). */
    @GetMapping({"/create", "/add", "/edit", "/edit/{id}"})
    public String noForm(jakarta.servlet.http.HttpServletRequest request) {
        return MenuModule.redirectToIndex(request, "localization");
    }
}
