package com.example.consumer.controller;

import org.hashtagcms.admin.cmsmodel.CountryWrapper;
import org.hashtagcms.admin.controller.BaseController;
import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.core.model.Country;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.Map;

/**
 * Consumer override for the shipped /country admin controller.
 *
 * <p>Annotated with {@link HashtagAdminController} using bean name {@code countryController},
 * so it satisfies {@code @ConditionalOnMissingBean(name = "countryController")} in
 * {@code AdminAutoConfiguration} and replaces the shipped controller entirely.</p>
 */
@HashtagAdminController("countryController")
@RequestMapping("/country")
public class CustomCountryController extends BaseController<Country, Long> {

    public CustomCountryController(CountryWrapper countryWrapper) {
        super(countryWrapper);
    }

    @Override
    protected void configure() {
        dataFields("id", "iso_code", "lang.name", "zone.name");
        dataWith("lang", "zone");
        actionFields("edit");
    }

    /**
     * Custom endpoint added by the consumer to demonstrate extended controller functionality.
     */
    @GetMapping("/custom-action")
    @ResponseBody
    public Map<String, Object> customAction() {
        return Map.of(
                "status", "success",
                "message", "Custom CountryController override active",
                "custom", true
        );
    }
}
