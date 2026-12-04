package org.hashtagcms.admin.controller;

import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.admin.cmsmodel.CmsLogWrapper;
import org.hashtagcms.core.model.CmsLog;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * Default {@code /cmslog} admin controller.
 * Registered as an overridable default bean in {@code AdminAutoConfiguration}.
 */
@HashtagAdminController
@RequestMapping("/cmslog")
public class CmslogController extends BaseController<CmsLog, Long> {



    public CmslogController(CmsLogWrapper cmsLogWrapper) {
        super(cmsLogWrapper);
    }

    @Override
    protected void configure() {
        dataFields("id", "user.name", "module.name", "record_id", "action_performed", "created_at");
        dataWith("user", "module");
        actionFields();
        showAddButton(false);
        moreActions(java.util.List.of(
                java.util.Map.of(
                        "label", "Show all info",
                        "css", "js_ajax",
                        "icon_css", "fa fa-info-circle",
                        "hrefAttributes", java.util.Map.of(
                                "data-info", "cmslog",
                                "data-editable", false,
                                "data-excludefields", java.util.List.of("user", "module")
                        ),
                        "action", "showinfo",
                        "action_append_field", "id"
                )
        ));
    }
}
