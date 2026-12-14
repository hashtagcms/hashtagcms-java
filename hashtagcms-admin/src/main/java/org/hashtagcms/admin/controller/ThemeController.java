package org.hashtagcms.admin.controller;

import java.util.Objects;
import org.hashtagcms.admin.util.validation.Rule;
import org.hashtagcms.admin.util.AdminMessages;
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

        String alias = Objects.toString(request.get("alias"), "").toUpperCase(Locale.ROOT);
        Map<String, Object> data = new HashMap<>(request);
        data.put("alias", alias); // checked as it is saved: upper case
        Map<String, Object> rules = new HashMap<>(RULES);
        rules.put("alias", List.of(RULES.get("alias"), Rule.unique("themes").where("site_id", longOrNull(request.get("site_id")))
                .whereNull("deleted_at").ignore(editingId(request))));
        var validation = validator.validate(data, rules, Map.of("alias.unique", AdminMessages.get("admin.alias_taken.theme", alias)));
        if (validation.fails()) return validationError(validation, request, model);

        Long siteId;
        try {
            siteId = Long.valueOf(request.get("site_id").toString().trim());
        } catch (NumberFormatException e) {
            return formWithErrors(request, model, AdminMessages.get("validation.integer", "site id"));
        }
        String skeletonError = skeletonError(request.get("skeleton").toString(), siteId);
        if (skeletonError != null) return formWithErrors(request, model, Map.of("skeleton", skeletonError)); // under the field, like PHP

        Map<String, Object> saveData = pick(request, "id", "name", "skeleton", "body_class", "header_content", "footer_content");
        saveData.put("alias", alias);
        saveData.put("site_id", siteId);
        saveData.put("directory", kebabLower(request.get("directory")));
        try {
            String preview = imageFieldValue("theme", imgPreview, "img_preview", request);
            if (preview != null) saveData.put("img_preview", preview);
        } catch (IllegalArgumentException e) {
            return formWithErrors(request, model, Map.of("img_preview", e.getMessage()));
        }

        String view = saveEntityData(request, saveData, model);
        clearSiteConfigCache(siteId);
        return view;
    }

    /** PHP's skeleton checks; the message for the save page, or null when the skeleton is fine. */
    String skeletonError(String skeleton, Long siteId) {
        List<String> withSpaces = new ArrayList<>();
        Matcher tags = TAG.matcher(skeleton);
        while (tags.find()) {
            if (tags.group().contains(" ")) withSpaces.add(tags.group());
        }
        if (!withSpaces.isEmpty()) {
            return AdminMessages.get("admin.skeleton.tags_with_spaces", String.join(", ", withSpaces));
        }
        Set<String> hooks = matches(HOOK_TAG, skeleton);
        if (!hooks.isEmpty()) {
            hooks.removeAll(existing("SELECT alias FROM hooks WHERE deleted_at IS NULL AND alias IN (%s)", hooks, null));
            if (!hooks.isEmpty()) return AdminMessages.get("admin.skeleton.hooks_missing", String.join(", ", hooks));
        }
        Set<String> modules = matches(MODULE_TAG, skeleton);
        if (!modules.isEmpty()) {
            modules.removeAll(existing("SELECT alias FROM modules WHERE deleted_at IS NULL AND site_id = ? AND alias IN (%s)", modules, siteId));
            if (!modules.isEmpty()) return AdminMessages.get("admin.skeleton.modules_missing", String.join(", ", modules));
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
