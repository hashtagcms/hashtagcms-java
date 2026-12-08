package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.cmsmodel.ThemeWrapper;
import org.hashtagcms.admin.util.HashtagCmsValidator;
import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.admin.service.ViewRenderer;
import org.hashtagcms.core.model.Theme;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Default {@code /theme} admin controller.
 * Registered as an overridable default bean in {@code AdminAutoConfiguration}.
 */
@HashtagAdminController
@RequestMapping("/theme")
public class ThemeController extends BaseController<Theme, Long> {



    @Autowired private HashtagCmsValidator validator;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    public ThemeController(ThemeWrapper themeWrapper) {
        super(themeWrapper);
    }

    
    
    protected void configure() {
        dataFields("id", "name", "alias", "directory", "updated_at");
        actionFields("edit", "delete");
        minResults(1);
    }

    /** PHP {@code ThemeController::store} rules. */
    static final Map<String, String> RULES = Map.of(
            "site_id", "required|integer",
            "name", "required|max:60",
            "alias", "required|max:60",
            "directory", "required|max:60",
            "body_class", "max:255",
            "skeleton", "required");

    private static final Pattern TAG = Pattern.compile("%\\{(.*?)}%");
    private static final Pattern HOOK_TAG = Pattern.compile("%\\{cms\\.hook\\.(.*?)}%");
    private static final Pattern MODULE_TAG = Pattern.compile("%\\{cms\\.module\\.(.*?)}%");

    /**
     * Saves a theme as PHP does: the alias is upper case and unique per site, the directory is kebab case,
     * the skeleton's {@code %{...}%} tags may not contain spaces and must name hooks and site modules that
     * exist, and the preview image can be uploaded or removed.
     */
    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request,
                        @RequestParam(value = "img_preview", required = false) MultipartFile imgPreview,
                        org.springframework.ui.Model model) {
        request = new HashMap<>(request);
        request.remove("img_preview"); // only an uploaded file may set it

        var validation = validator.validate(request, RULES);
        if (validation.fails()) return validationError(validation, request, model);

        Long siteId;
        try {
            siteId = Long.valueOf(request.get("site_id").toString().trim());
        } catch (NumberFormatException e) {
            return formWithErrors(request, model, "The site id field must be an integer.");
        }
        Long ownId = isEdit(request) ? parseId(request) : null;
        String alias = request.get("alias").toString().toUpperCase(Locale.ROOT);
        if (aliasTaken(siteId, alias, ownId)) {
            return formWithErrors(request, model, "The alias \"" + alias + "\" is already used by another theme of this site.");
        }
        String skeletonError = skeletonError(request.get("skeleton").toString(), siteId);
        if (skeletonError != null) return formWithErrors(request, model, skeletonError);

        Map<String, Object> saveData = pick(request, "id", "name", "skeleton", "body_class", "header_content", "footer_content");
        saveData.put("alias", alias);
        saveData.put("site_id", siteId);
        saveData.put("directory", kebabLower(request.get("directory")));
        try {
            String preview = imageFieldValue("theme", imgPreview, "img_preview", request);
            if (preview != null) saveData.put("img_preview", preview);
        } catch (IllegalArgumentException e) {
            return formWithErrors(request, model, e.getMessage());
        }

        String view = saveEntityData(request, saveData, model);
        clearSiteConfigCache(siteId);
        return view;
    }

    /** True when another live theme of the site already uses this alias. */
    boolean aliasTaken(Long siteId, String alias, Long ownId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM themes WHERE site_id = ? AND alias = ? AND deleted_at IS NULL AND id <> ?",
                Integer.class, siteId, alias, ownId == null ? 0L : ownId);
        return count != null && count > 0;
    }

    /** PHP's skeleton checks; the message for the save page, or null when the skeleton is fine. */
    String skeletonError(String skeleton, Long siteId) {
        List<String> withSpaces = new ArrayList<>();
        Matcher tags = TAG.matcher(skeleton);
        while (tags.find()) {
            if (tags.group().contains(" ")) withSpaces.add(tags.group());
        }
        if (!withSpaces.isEmpty()) {
            return "The following tags contain spaces, which are not allowed: " + String.join(", ", withSpaces);
        }
        Set<String> hooks = matches(HOOK_TAG, skeleton);
        if (!hooks.isEmpty()) {
            hooks.removeAll(existing("SELECT alias FROM hooks WHERE deleted_at IS NULL AND alias IN (%s)", hooks, null));
            if (!hooks.isEmpty()) return "The following hooks are not available: " + String.join(", ", hooks);
        }
        Set<String> modules = matches(MODULE_TAG, skeleton);
        if (!modules.isEmpty()) {
            modules.removeAll(existing("SELECT alias FROM modules WHERE deleted_at IS NULL AND site_id = ? AND alias IN (%s)", modules, siteId));
            if (!modules.isEmpty()) return "The following modules are not available for this site: " + String.join(", ", modules);
        }
        return null;
    }

    private static Set<String> matches(Pattern pattern, String text) {
        Set<String> found = new LinkedHashSet<>();
        Matcher m = pattern.matcher(text);
        while (m.find()) found.add(m.group(1));
        return found;
    }

    private List<String> existing(String sql, Set<String> aliases, Long siteId) {
        List<Object> args = new ArrayList<>();
        if (siteId != null) args.add(siteId);
        args.addAll(aliases);
        String marks = String.join(",", java.util.Collections.nCopies(aliases.size(), "?"));
        return jdbcTemplate.queryForList(String.format(sql, marks), String.class, args.toArray());
    }
}
