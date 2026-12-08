package org.hashtagcms.admin.config;

import org.hashtagcms.admin.service.PermissionService;
import org.hashtagcms.common.web.HashtagAdminController;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.PathMatchConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Applies the admin URL prefix ({@code htcms.admin.prefix}, default {@code /admin})
 * to admin controllers. A controller qualifies if it lives in the shipped
 * {@code org.hashtagcms.admin.controller} package <em>or</em> is annotated with
 * {@link HashtagAdminController} — so a consumer's override controller in their own
 * package still maps under {@code /admin}.
 */
@Slf4j
@Configuration
public class AdminWebConfig implements WebMvcConfigurer {

    @Value("${htcms.admin.prefix:/admin}")
    private String adminPrefix;

    /** The admin's sign-in pages ({@code AdminAuthController}): open to guests, no permission or cache work. */
    static final java.util.List<String> SIGN_IN_PATHS = java.util.List.of("/login", "/password/**");

    private final PermissionService permissionService;

    @Value("${htcms.storage.local.upload-dir:uploads}")
    private String uploadDir;

    @Value("${htcms.storage.local.base-url:/uploads}")
    private String uploadBaseUrl;

    /** Granted sites for the interceptor's site check (PHP BeMiddleware); optional so slim test contexts still start. */
    private final org.springframework.beans.factory.ObjectProvider<org.hashtagcms.core.repo.jparepos.SiteRepository> siteRepository;

    /** Clears the frontend caches after an admin change (optional so slim test contexts still start). */
    private final org.springframework.beans.factory.ObjectProvider<org.hashtagcms.core.cache.SiteConfigCacheEvictor> cacheEvictor;

    public AdminWebConfig(PermissionService permissionService,
                          org.springframework.beans.factory.ObjectProvider<org.hashtagcms.core.repo.jparepos.SiteRepository> siteRepository,
                          org.springframework.beans.factory.ObjectProvider<org.hashtagcms.core.cache.SiteConfigCacheEvictor> cacheEvictor) {
        this.permissionService = permissionService;
        this.siteRepository = siteRepository;
        this.cacheEvictor = cacheEvictor;
    }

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
        log.info("[admin] mapped local storage resource handlers: {}/** -> {}", baseUrl, fileLocation);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        var sites = siteRepository.getIfAvailable();
        registry.addInterceptor(new AdminPermissionInterceptor(permissionService, sites == null ? null : userId ->
                        sites.findSitesByUserId(userId).stream()
                                .map(org.hashtagcms.core.model.Site::getId)
                                .filter(java.util.Objects::nonNull)
                                .toList()))
                .addPathPatterns(adminPrefix + "/**")
                .excludePathPatterns(SIGN_IN_PATHS.stream().map(p -> adminPrefix + p).toList());
        registry.addInterceptor(new AdminCacheEvictionInterceptor(cacheEvictor))
                .addPathPatterns(adminPrefix + "/**")
                .excludePathPatterns(SIGN_IN_PATHS.stream().map(p -> adminPrefix + p).toList());
    }

    @Override
    public void configurePathMatch(PathMatchConfigurer configurer) {
        log.info("[admin] applying URL prefix '{}'", adminPrefix);
        configurer.addPathPrefix(adminPrefix, c ->
                c.getPackageName().startsWith("org.hashtagcms.admin.controller")
                        || AnnotatedElementUtils.hasAnnotation(c, HashtagAdminController.class));
    }
}
