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
        dataFields("id", "name", "image", "body_css", "start_date", "end_date", "publish_status", "updated_at");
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
                        Long id = Long.valueOf(idObj.toString());
                        Integer pos = Integer.valueOf(posObj.toString());
                        count += jdbcTemplate.update("UPDATE festivals SET position = ? WHERE id = ?", pos, id);
                    }
                }
            }
        }
        clearSiteConfigCache(null);
        return org.springframework.http.ResponseEntity.ok(Map.of("isSaved", true, "indexUpdated", count, "affected", count));
    }

    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request, Model model) {
        var validation = validator.validate(request, Map.of(
                "name", "required|max:100",
                "start_date", "required",
                "end_date", "required"
        ));
        if (validation.fails()) return validationError(validation, request, model);

        Map<String, Object> saveData = pick(request, "id", "site_id", "name", "image", "body_css", "lottie",
                "width", "height", "background", "speed", "position_css", "top", "left", "z_index",
                "play_mode", "direction", "autoplay", "loop", "hover", "controls", "hide_on_complete",
                "extra", "start_date", "end_date", "publish_status", "position");
        Long userId = (viewRenderer != null && viewRenderer.getUser() != null) ? viewRenderer.getUser().getId() : 1L;
        boolean isCreate = !request.containsKey("id") || "0".equals(String.valueOf(request.get("id"))) || String.valueOf(request.get("id")).isBlank();
        if (isCreate) saveData.put("insert_by", userId);
        saveData.put("update_by", userId);

        return saveEntityData(request, saveData, model);
    }
}

