package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.cmsmodel.CityWrapper;
import org.hashtagcms.admin.service.ViewRenderer;
import org.hashtagcms.admin.util.HashtagCmsValidator;
import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.core.model.City;
import org.hashtagcms.core.repo.jparepos.CountryRepository;
import org.hashtagcms.core.repo.jparepos.ZoneRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Map;

/**
 * Default {@code /city} admin controller. Registered as an overridable
 * default bean (see {@code AdminAutoConfiguration}) under the bean name
 * {@code cityController}: a consuming app that declares its own bean named
 * {@code cityController} (typically extending {@link BaseController}) replaces
 * this one entirely — the Laravel "publish &amp; override" behaviour.
 */
@HashtagAdminController
@RequestMapping("/city")
public class CityController extends BaseController<City, Long> {



    @Autowired private CountryRepository countryRepository;
    @Autowired private ZoneRepository zoneRepository;
    @Autowired private HashtagCmsValidator validator;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    public CityController(CityWrapper cityWrapper) {
        super(cityWrapper);
    }

    
    protected void configure() {
        dataFields("id", "name", "country.name", "zone.name as Zone", "airport_code");
        dataWith("country", "zone");
        actionFields("edit", "delete");

        bindData("countries", () -> jdbcTemplate.queryForList(
                "SELECT c.id, COALESCE(cl.name, c.iso_code) as name FROM countries c LEFT JOIN country_langs cl ON c.id = cl.country_id AND (cl.lang_id = 1 OR cl.lang_id IS NULL) ORDER BY name ASC"));
        bindData("zones", () -> zoneRepository.findAll());
    }

    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request, Model model) {
        // PHP CityController::store rules.
        var validation = validator.validate(request, Map.of(
                "name", "required|max:100",
                "country_id", "required|numeric",
                "zone_id", "numeric",
                "iso_code", "max:7",
                "tax_behavior", "integer",
                "airport_name", "max:256",
                "airport_code", "max:20",
                "latitude", "numeric|between:-90,90",
                "longitude", "numeric|between:-180,180"
        ));
        if (validation.fails()) return validationError(validation, request, model);

        Map<String, Object> saveData = pick(request, "id", "name", "country_id", "zone_id", "iso_code", "airport_code", "airport_name", "tax_behavior", "latitude", "longitude");
        // PHP: the city's zone is always its country's zone; the posted zone_id is not used.
        Long zoneId = countryZoneId(request.get("country_id"));
        if (zoneId != null) saveData.put("zone_id", zoneId);
        if (saveData.get("tax_behavior") == null || String.valueOf(saveData.get("tax_behavior")).isBlank()) {
            saveData.put("tax_behavior", 0);
        }

        Long userId = (viewRenderer != null && viewRenderer.getUser() != null) ? viewRenderer.getUser().getId() : 1L;
        boolean isCreate = !request.containsKey("id") || "0".equals(String.valueOf(request.get("id"))) || String.valueOf(request.get("id")).isBlank();
        if (isCreate) saveData.put("insert_by", userId);
        saveData.put("update_by", userId);

        return saveEntityData(request, saveData, model);
    }

    /** The zone of the country, or null when the country is unknown. */
    Long countryZoneId(Object countryId) {
        if (countryId == null) return null;
        try {
            long id = Long.parseLong(countryId.toString().trim());
            return countryRepository.findById(id)
                    .map(c -> c.getZone() != null ? c.getZone().getId() : null)
                    .orElse(null);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
