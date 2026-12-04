package org.hashtagcms.admin.controller;

import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.admin.cmsmodel.CountryWrapper;
import org.hashtagcms.admin.service.ViewRenderer;
import org.hashtagcms.admin.util.HashtagCmsValidator;
import org.hashtagcms.core.model.Country;
import org.hashtagcms.core.repo.jparepos.CurrencyRepository;
import org.hashtagcms.core.repo.jparepos.ZoneRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.Map;


/**
 * Default {@code /country} admin controller. It is registered as an overridable
 * default bean (see {@code AdminAutoConfiguration}) under the bean name
 * {@code countryController}: a consuming app that declares its own bean named
 * {@code countryController} (typically extending {@link BaseController}) replaces
 * this one entirely — the Laravel "publish &amp; override" behaviour. Handler
 * mapping is driven by the class-level {@link RequestMapping}, so no stereotype
 * annotation is required.
 */
@HashtagAdminController
@RequestMapping("/country")
public class CountryController extends BaseController<Country, Long> {



    @Autowired private ZoneRepository zoneRepository;
    @Autowired private CurrencyRepository currencyRepository;
    @Autowired private HashtagCmsValidator validator;

    public CountryController(CountryWrapper countryWrapper) {
        super(countryWrapper);
    }

    
    protected void configure() {
        dataFields("id", "iso_code", "lang.name", "zone.name", "updated_at");
        dataWith("lang", "zone");
        actionFields("edit", "delete");
        bindData("zones",      () -> zoneRepository.findAll());
        bindData("currencies", () -> currencyRepository.findAll());
    }

    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request, Model model) {

        var validation = validator.validate(request, Map.of(
                "zone_id",     "required|numeric",
                "iso_code",    "required|max:255",
                "currency_id", "required|numeric",
                "lang_name",   "required|max:65"
        ));
        if (validation.fails()) return validationError(validation, request, model);

        Map<String, Object> saveData = pick(request,
                "id", "iso_code", "call_prefix", "zone_id", "currency_id",
                "need_zip_code", "zip_code_format", "contains_states",
                "need_identification_number", "display_tax_label");

        Long userId = (viewRenderer != null && viewRenderer.getUser() != null) ? viewRenderer.getUser().getId() : 1L;
        boolean isCreate = !request.containsKey("id") || "0".equals(String.valueOf(request.get("id"))) || String.valueOf(request.get("id")).isBlank();
        if (isCreate) saveData.put("insert_by", userId);
        saveData.put("update_by", userId);

        Map<String, Object> langData = Map.of("name", request.getOrDefault("lang_name", ""));

        return saveWithLang(request, saveData, langData, model);
    }
}
