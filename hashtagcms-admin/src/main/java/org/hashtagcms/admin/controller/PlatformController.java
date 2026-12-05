package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.cmsmodel.PlatformWrapper;
import org.hashtagcms.admin.util.HashtagCmsValidator;
import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.admin.service.ViewRenderer;
import org.hashtagcms.core.model.Platform;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Map;

/**
 * Default {@code /platform} admin controller.
 * Registered as an overridable default bean in {@code AdminAutoConfiguration}.
 */
@HashtagAdminController
@RequestMapping("/platform")
public class PlatformController extends BaseController<Platform, Long> {



    @Autowired private HashtagCmsValidator validator;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    public PlatformController(PlatformWrapper platformWrapper) {
        super(platformWrapper);
    }

    
    
    protected void configure() {
        dataFields("id", "name", "link_rewrite", "updated_at");
        dataWith("site");
        minResults(1);
        actionFields("edit", "delete");
    }

    /** PHP's {@code regex:/^\\w{1,}$/} on the link rewrite. */
    static final java.util.regex.Pattern LINK_REWRITE = java.util.regex.Pattern.compile("^\\w+$");

    /**
     * Saves a platform as PHP does: the link rewrite is letters, digits or "_", lower case, and unique among
     * live platforms.
     */
    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request, Model model) {
        var validation = validator.validate(request, Map.of(
                "name", "required|max:100",
                "link_rewrite", "required|max:100"
        ));
        if (validation.fails()) return validationError(validation, request, model);

        String linkRewrite = request.get("link_rewrite").toString().trim();
        if (!LINK_REWRITE.matcher(linkRewrite).matches()) {
            return renderSaveInfo(request, model, "The link rewrite may only contain letters, digits and \"_\".");
        }
        linkRewrite = linkRewrite.toLowerCase(java.util.Locale.ROOT);
        if (linkRewriteTaken(linkRewrite, isEdit(request) ? parseId(request) : null)) {
            return renderSaveInfo(request, model, "The link rewrite \"" + linkRewrite + "\" is already used by another platform.");
        }

        Map<String, Object> saveData = pick(request, "id", "name");
        saveData.put("link_rewrite", linkRewrite);
        return saveEntityData(request, saveData, model);
    }

    /** True when another live platform already uses this link rewrite. */
    boolean linkRewriteTaken(String linkRewrite, Long ownId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM platforms WHERE link_rewrite = ? AND deleted_at IS NULL AND id <> ?",
                Integer.class, linkRewrite, ownId == null ? 0L : ownId);
        return count != null && count > 0;
    }
}
