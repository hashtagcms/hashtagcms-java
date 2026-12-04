package hashtag.cms.admin.controller;

import hashtag.cms.admin.service.ViewRenderer;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import hashtag.cms.common.web.HashtagAdminController;
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.HashMap;
import java.util.Map;

/**
 * Default {@code /setting} admin controller.
 * Registered as an overridable default bean in {@code AdminAutoConfiguration}.
 */
@HashtagAdminController
@RequestMapping("/setting")
public class SettingController {

    private final ViewRenderer viewRenderer;

    public SettingController(ViewRenderer viewRenderer) {
        this.viewRenderer = viewRenderer;
    }

    @GetMapping({"", "/"})
    public String index(Model model) {
        Map<String, Object> viewData = new HashMap<>();
        viewData.put("controllerName", "setting");
        return viewRenderer.render(viewRenderer.view("common/index"), viewData, model);
    }
}
