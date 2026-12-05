package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.cmsmodel.ZoneWrapper;
import org.hashtagcms.admin.util.HashtagCmsValidator;
import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.core.model.Zone;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Map;

/**
 * Default {@code /zone} admin controller. Registered as an overridable
 * default bean (see {@code AdminAutoConfiguration}) under the bean name
 * {@code zoneController}: a consuming app that declares its own bean named
 * {@code zoneController} (typically extending {@link BaseController}) replaces
 * this one entirely — the Laravel "publish &amp; override" behaviour.
 */
@HashtagAdminController
@RequestMapping("/zone")
public class ZoneController extends BaseController<Zone, Long> {



    @Autowired
    private HashtagCmsValidator validator;

    public ZoneController(ZoneWrapper zoneWrapper) {
        super(zoneWrapper);
    }

    @Override
    protected void configure() {
        dataFields("id", "name", "updated_at");
        actionFields("edit", "delete");
        minResults(7); // PHP: no delete button once only 7 zones are left
    }

    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request, Model model) {
        var validation = validator.validate(request, Map.of(
                "name", "required|max:100"
        ));
        if (validation.fails()) return validationError(validation, request, model);

        Map<String, Object> saveData = pick(request, "id", "name");
        return saveEntityData(request, saveData, model);
    }
}
