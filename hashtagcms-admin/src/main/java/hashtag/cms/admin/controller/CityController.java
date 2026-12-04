package hashtag.cms.admin.controller;

import hashtag.cms.admin.cmsmodel.CityWrapper;
import hashtag.cms.admin.service.ViewRenderer;
import hashtag.cms.admin.util.HashtagCmsValidator;
import hashtag.cms.common.web.HashtagAdminController;
import hashtag.cms.core.model.City;
import hashtag.cms.core.repo.jparepos.CountryRepository;
import hashtag.cms.core.repo.jparepos.ZoneRepository;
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
        var validation = validator.validate(request, Map.of(
                "name", "required|max:100",
                "country_id", "required|numeric"
        ));
        if (validation.fails()) return validationError(validation, request, model);

        Map<String, Object> saveData = pick(request, "id", "name", "country_id", "zone_id", "iso_code", "airport_code", "airport_name", "tax_behavior", "latitude", "longitude");

        Long userId = (viewRenderer != null && viewRenderer.getUser() != null) ? viewRenderer.getUser().getId() : 1L;
        boolean isCreate = !request.containsKey("id") || "0".equals(String.valueOf(request.get("id"))) || String.valueOf(request.get("id")).isBlank();
        if (isCreate) saveData.put("insert_by", userId);
        saveData.put("update_by", userId);

        return saveEntityData(request, saveData, model);
    }
}
