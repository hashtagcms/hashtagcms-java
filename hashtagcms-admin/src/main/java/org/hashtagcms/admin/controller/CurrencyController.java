package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.cmsmodel.CurrencyWrapper;
import org.hashtagcms.admin.util.HashtagCmsValidator;
import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.admin.service.ViewRenderer;
import org.hashtagcms.core.model.Currency;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Map;

/**
 * Default {@code /currency} admin controller. Registered as an overridable
 * default bean (see {@code AdminAutoConfiguration}) under the bean name
 * {@code currencyController}: a consuming app that declares its own bean named
 * {@code currencyController} (typically extending {@link BaseController}) replaces
 * this one entirely — the Laravel "publish &amp; override" behaviour.
 */
@HashtagAdminController
@RequestMapping("/currency")
public class CurrencyController extends BaseController<Currency, Long> {



    @Autowired private HashtagCmsValidator validator;

    public CurrencyController(CurrencyWrapper currencyWrapper) {
        super(currencyWrapper);
    }

    
    
    protected void configure() {
        dataFields("id", "name", "iso_code", "iso_code_num", "sign", "format", "conversion_rate", "updated_at");
        minResults(1);
        actionFields("edit", "delete");
    }

    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request, Model model) {
        var validation = validator.validate(request, Map.of(
                "name", "required|max:100",
                "iso_code", "required|max:10",
                "iso_code_num", "required|numeric",
                "sign", "required|max:10"
        ));
        if (validation.fails()) return validationError(validation, request, model);

        Map<String, Object> saveData = pick(request, "id", "name", "iso_code", "iso_code_num", "sign", "blank", "format", "decimals", "conversion_rate");
        Long userId = (viewRenderer != null && viewRenderer.getUser() != null) ? viewRenderer.getUser().getId() : 1L;
        boolean isCreate = !request.containsKey("id") || "0".equals(String.valueOf(request.get("id"))) || String.valueOf(request.get("id")).isBlank();
        if (isCreate) saveData.put("insert_by", userId);
        saveData.put("update_by", userId);

        return saveEntityData(request, saveData, model);
    }
}
