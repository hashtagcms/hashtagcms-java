package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.cmsmodel.FestivalWrapper;
import org.hashtagcms.admin.util.HashtagCmsValidator;
import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.admin.service.ViewRenderer;
import org.hashtagcms.core.model.Festival;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

/**
 * Default {@code /festival} admin controller.
 * Registered as an overridable default bean in {@code AdminAutoConfiguration}.
 */
@HashtagAdminController
@RequestMapping("/festival")
public class FestivalController extends BaseController<Festival, Long> {



    @Autowired private HashtagCmsValidator validator;

    public FestivalController(FestivalWrapper festivalWrapper) {
        super(festivalWrapper);
    }

    @Autowired private org.hashtagcms.core.repo.jparepos.FestivalRepository festivalRepository;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    
    
    protected void configure() {
        // PHP: ['label' => 'Image', 'key' => 'image', 'isImage' => true], so the list shows the picture, not its path
        dataFields("id", "name", Map.of("label", "Image", "key", "image", "isImage", true),
                "body_css", "start_date", "end_date", "publish_status", "updated_at");
        actionFields("edit", "delete");
        moreActionBarItems(java.util.List.of(
                java.util.Map.of(
                        "label", "Sort",
                        "as", "icon",
                        "icon_css", "fa fa-sort",
                        "action", "festival/sort"
                )
        ));
    }

    @org.springframework.web.bind.annotation.GetMapping("/sort")
    public String sort(Model model) {
        var allFestivals = festivalRepository.findAll(
                org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.ASC, "position")
        );
        Map<String, Object> viewData = new java.util.HashMap<>();
        viewData.put("backURL", basePath2);
        viewData.put("data", allFestivals);
        viewData.put("fields", Map.of("id", "id", "label", "name"));
        viewData.put("moduleName", "Festival");
        viewData.put("controllerName", "festival");
        return viewRenderer.render(viewRenderer.view("common/sorting"), viewData, model);
    }

    @PostMapping("/updateIndex")
    @org.springframework.web.bind.annotation.ResponseBody
    public org.springframework.http.ResponseEntity<?> updateIndex(@org.springframework.web.bind.annotation.RequestBody Map<String, Object> payload) {
        Object rawData = payload.get("data");
        int count = 0;
        if (rawData instanceof java.util.List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> m) {
                    Object idObj = m.get("id");
                    Object posObj = m.get("position");
                    if (idObj != null && posObj != null) {
                        long id;
                        int pos;
                        try {
                            id = Long.parseLong(idObj.toString().trim());
                            pos = Integer.parseInt(posObj.toString().trim());
                        } catch (NumberFormatException e) {
                            continue; // not a row this list can hold: skipped, as PHP's (int) cast would not fail
                        }
                        count += jdbcTemplate.update("UPDATE festivals SET position = ? WHERE id = ?", pos, id);
                    }
                }
            }
        }
        clearSiteConfigCache(null);
        fireSorted(rawData);
        return org.springframework.http.ResponseEntity.ok(Map.of("isSaved", true, "indexUpdated", count, "affected", count));
    }

    /**
     * Saves a festival as PHP does: name and both dates required; the background image and the Lottie
     * file can be uploaded or removed ({@code image_deleted}, {@code lottie_deleted}); a blank layer is
     * 9999999 and a missing direction is 1; a new festival goes to the end of the site's order.
     */
    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request,
                        @RequestParam(value = "image", required = false) MultipartFile image,
                        @RequestParam(value = "lottie", required = false) MultipartFile lottie,
                        Model model) {
        request = new java.util.HashMap<>(request);
        request.remove("image");  // only an uploaded file may set these
        request.remove("lottie");

        var validation = validator.validate(request, Map.of(
                "site_id", "required|numeric",
                "name", "required|max:255",
                "body_css", "max:255",
                "start_date", "required",
                "end_date", "required"
        ));
        if (validation.fails()) return validationError(validation, request, model);

        Map<String, Object> saveData = pick(request, "id", "name", "body_css",
                "width", "height", "background", "speed", "position_css", "top", "left",
                "play_mode", "autoplay", "loop", "hover", "controls", "hide_on_complete",
                "extra", "publish_status");
        Long siteId = Long.valueOf(request.get("site_id").toString().trim());
        saveData.put("site_id", siteId);
        // each date error under its own field, like PHP
        for (String dateField : new String[]{"start_date", "end_date"}) {
            try {
                saveData.put(dateField, parseDateTime(request.get(dateField)));
            } catch (IllegalArgumentException e) {
                return formWithErrors(request, model, Map.of(dateField, e.getMessage()));
            }
        }
        saveData.put("z_index", blank(request.get("z_index")) ? 9999999 : request.get("z_index"));
        saveData.put("direction", blank(request.get("direction")) ? 1 : request.get("direction"));
        // The form has no speed field: a blank speed keeps the column default (1), so the API answers speed 1 as PHP does
        if (blank(saveData.get("speed"))) {
            if (isEdit(request)) saveData.remove("speed"); else saveData.put("speed", 1);
        }
        // Laravel turns empty strings into null (ConvertEmptyStringsToNull): an empty body class or extra is null in PHP
        for (String text : new String[] {"body_css", "extra"}) {
            if (saveData.containsKey(text) && blank(saveData.get(text))) saveData.put(text, null);
        }
        for (String flag : new String[] {"publish_status", "hide_on_complete", "autoplay", "loop", "hover", "controls"}) {
            saveData.putIfAbsent(flag, 0);
        }
        try {
            String imagePath = imageFieldValue("festival", image, "image", request);
            if (imagePath != null) saveData.put("image", imagePath);
        } catch (IllegalArgumentException e) {
            return formWithErrors(request, model, Map.of("image", e.getMessage()));
        }
        try {
            String lottiePath = uploadJson("festival", lottie);
            if (lottiePath != null) {
                saveData.put("lottie", lottiePath);
            } else if (isTicked(lastSubmittedValue("lottie_deleted", request.get("lottie_deleted")))) {
                saveData.put("lottie", "");
            }
        } catch (IllegalArgumentException e) {
            return formWithErrors(request, model, Map.of("lottie", e.getMessage()));
        }
        if (!isEdit(request)) {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM festivals WHERE site_id = ? AND deleted_at IS NULL", Integer.class, siteId);
            saveData.put("position", (count == null ? 0 : count) + 1);
        }

        String view = saveEntityData(request, saveData, model);
        clearSiteConfigCache(siteId);
        return view;
    }

    private static boolean blank(Object value) {
        return value == null || value.toString().isBlank();
    }

    private static boolean isTicked(Object value) {
        return value != null && !value.toString().isBlank() && !"0".equals(value.toString());
    }
}

