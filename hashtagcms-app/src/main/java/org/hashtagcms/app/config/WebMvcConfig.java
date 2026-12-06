package org.hashtagcms.app.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.PathMatchConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Bundle-level web configuration. URL prefixing for admin ({@code /admin}) and API
 * ({@code /api/hashtagcms}) controllers now ships with those modules ({@code AdminWebConfig} /
 * {@code ApiWebConfig}) so it also applies when a module is used standalone; this
 * class only carries bundle-wide concerns such as locale handling. Frontend
 * controllers remain at root {@code /}.
 */
@Slf4j
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    @org.springframework.context.annotation.Bean
    public org.springframework.web.servlet.LocaleResolver localeResolver() {
        org.springframework.web.servlet.i18n.SessionLocaleResolver slr = new org.springframework.web.servlet.i18n.SessionLocaleResolver();
        slr.setDefaultLocale(java.util.Locale.US);
        return slr;
    }

    @org.springframework.context.annotation.Bean
    public org.springframework.web.servlet.i18n.LocaleChangeInterceptor localeChangeInterceptor() {
        org.springframework.web.servlet.i18n.LocaleChangeInterceptor lci = new org.springframework.web.servlet.i18n.LocaleChangeInterceptor();
        lci.setParamName("lang");
        return lci;
    }

    @Value("${htcms.storage.local.upload-dir:uploads}")
    private String uploadDir;

    @Value("${htcms.storage.local.base-url:/uploads}")
    private String uploadBaseUrl;

    @Override
    public void addResourceHandlers(org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry registry) {
        java.nio.file.Path uploadPath = java.nio.file.Paths.get(uploadDir).toAbsolutePath().normalize();
        String fileLocation = "file:" + uploadPath.toString() + "/";
        String baseUrl = uploadBaseUrl.startsWith("/") ? uploadBaseUrl : "/" + uploadBaseUrl;
        if (baseUrl.endsWith("/")) baseUrl = baseUrl.substring(0, baseUrl.length() - 1);

        registry.addResourceHandler(baseUrl + "/**")
                .addResourceLocations(fileLocation);

        if (!baseUrl.equals("/media")) {
            registry.addResourceHandler("/media/**")
                    .addResourceLocations(fileLocation + "media/");
        }

        registry.addResourceHandler("/storage/media/**")
                .addResourceLocations(fileLocation + "media/");
        log.info("[app] mapped local storage resource handlers: {}/** -> {}", baseUrl, fileLocation);
    }

    @Override
    public void addInterceptors(org.springframework.web.servlet.config.annotation.InterceptorRegistry registry) {
        registry.addInterceptor(localeChangeInterceptor());
    }
}
