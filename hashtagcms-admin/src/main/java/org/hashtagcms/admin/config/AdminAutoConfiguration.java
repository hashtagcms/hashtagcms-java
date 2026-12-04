package org.hashtagcms.admin.config;

import org.hashtagcms.admin.cmsmodel.*;
import org.hashtagcms.admin.controller.*;
import org.hashtagcms.admin.service.ViewRenderer;
import org.hashtagcms.core.config.CoreAutoConfiguration;
import org.hashtagcms.core.repo.jparepos.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * Auto-configuration for the HashtagCMS Admin (backend panel) module.
 *
 * <p><b>Overridable controllers (Laravel "publish &amp; override" pattern)</b><br>
 * Every shipped admin controller is excluded from the {@code @ComponentScan} and
 * instead registered as a {@code @Bean} guarded by
 * {@code @ConditionalOnMissingBean(name = "...")}. A consuming application can
 * therefore replace any individual controller by declaring its own Spring bean
 * with the same name — typically by extending the base class and annotating with
 * {@code @RestController("beanName")} or by providing a {@code @Bean} factory in
 * their own {@code @Configuration}.
 *
 * <p>Reference pattern (CountryController):
 * <ol>
 *   <li>Controller class carries only {@code @RequestMapping} — no stereotype.</li>
 *   <li>It is excluded from {@code @ComponentScan} here.</li>
 *   <li>A {@code @Bean(name)} + {@code @ConditionalOnMissingBean(name)} method
 *       here supplies the default instance.</li>
 * </ol>
 */
@AutoConfiguration(after = CoreAutoConfiguration.class)
@EnableConfigurationProperties(AdminProperties.class)
@EnableAsync
@ComponentScan(
        basePackages = "org.hashtagcms.admin",
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = {
                        AdminAutoConfiguration.class,
                        BaseController.class,
                        // Overridable controllers — registered via @Bean below
                        LocalizationController.class,
                        CountryController.class,
                        SiteController.class,
                        CityController.class,
                        CurrencyController.class,
                        ZoneController.class,
                        DashboardController.class,
                        ContactController.class,
                        SubscriberController.class,
                        CommentController.class,
                        CategoryController.class,
                        PageController.class,
                        BlogController.class,
                        HookController.class,
                        ThemeController.class,
                        ModuleController.class,
                        ModulepropertyController.class,
                        ModuletypeController.class,
                        StaticmoduleController.class,
                        PlatformController.class,
                        SitepropController.class,
                        RoleController.class,
                        PermissionController.class,
                        RolesrightController.class,
                        AuthorController.class,
                        LanguageController.class,
                        CmsmoduleController.class,
                        CmslogController.class,
                        GalleryController.class,
                        FestivalController.class,
                        HomepageController.class,
                        LayoutController.class,
                        SettingController.class,
                        AjaxController.class,
                        OauthController.class
                }))
public class AdminAutoConfiguration {

    /**
     * Dedicated, deliberately small thread pool for background site cloning (see
     * {@code SiteClonerService#cloneSiteAsync}) — a minimal {@code @Async} layer scoped
     * to this one feature, not a general-purpose task executor. Site cloning is rare and
     * each job already does its own work sequentially; a couple of threads is enough to
     * let a handful of clones run without blocking the admin UI's request thread.
     */
    @Bean(name = "siteClonerExecutor")
    @ConditionalOnMissingBean(name = "siteClonerExecutor")
    public TaskExecutor siteClonerExecutor(
            @Value("${cms.site-cloner.core-pool-size:1}") int corePoolSize,
            @Value("${cms.site-cloner.max-pool-size:2}") int maxPoolSize,
            @Value("${cms.site-cloner.queue-capacity:50}") int queueCapacity) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(corePoolSize);
        executor.setMaxPoolSize(maxPoolSize);
        executor.setQueueCapacity(queueCapacity);
        executor.setThreadNamePrefix("site-clone-");
        executor.initialize();
        return executor;
    }

    /**
     * Small pool for background language content copies (PHP: the queued
     * {@code CopyLangData} event), used by {@code CopyLangDataListener}.
     */
    @Bean(name = "langCopyExecutor")
    @ConditionalOnMissingBean(name = "langCopyExecutor")
    public TaskExecutor langCopyExecutor(
            @Value("${cms.lang-copy.core-pool-size:1}") int corePoolSize,
            @Value("${cms.lang-copy.max-pool-size:2}") int maxPoolSize,
            @Value("${cms.lang-copy.queue-capacity:50}") int queueCapacity) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(corePoolSize);
        executor.setMaxPoolSize(maxPoolSize);
        executor.setQueueCapacity(queueCapacity);
        executor.setThreadNamePrefix("lang-copy-");
        executor.initialize();
        return executor;
    }

    // ── Overridable default controllers ──────────────────────────────────────────

    @Bean(name = "countryController")
    @ConditionalOnMissingBean(name = "countryController")
    public CountryController countryController(CountryWrapper countryWrapper) {
        return new CountryController(countryWrapper);
    }

    @Bean(name = "siteController")
    @ConditionalOnMissingBean(name = "siteController")
    public SiteController siteController(SiteWrapper siteWrapper) {
        return new SiteController(siteWrapper);
    }

    @Bean(name = "cityController")
    @ConditionalOnMissingBean(name = "cityController")
    public CityController cityController(CityWrapper cityWrapper) {
        return new CityController(cityWrapper);
    }

    @Bean(name = "currencyController")
    @ConditionalOnMissingBean(name = "currencyController")
    public CurrencyController currencyController(CurrencyWrapper currencyWrapper) {
        return new CurrencyController(currencyWrapper);
    }

    @Bean(name = "zoneController")
    @ConditionalOnMissingBean(name = "zoneController")
    public ZoneController zoneController(ZoneWrapper zoneWrapper) {
        return new ZoneController(zoneWrapper);
    }

    @Bean(name = "dashboardController")
    @ConditionalOnMissingBean(name = "dashboardController")
    public DashboardController dashboardController(ContactRepository contactRepository,
                                                   SubscriberRepository subscriberRepository,
                                                   CommentRepository commentRepository,
                                                   CategoryRepository categoryRepository,
                                                   PageRepository pageRepository,
                                                   ViewRenderer viewRenderer,
                                                   AdminProperties adminProperties) {
        return new DashboardController(contactRepository, subscriberRepository, commentRepository, categoryRepository, pageRepository, viewRenderer, adminProperties);
    }

    @Bean(name = "contactController")
    @ConditionalOnMissingBean(name = "contactController")
    public ContactController contactController(ContactWrapper contactWrapper) {
        return new ContactController(contactWrapper);
    }

    @Bean(name = "subscriberController")
    @ConditionalOnMissingBean(name = "subscriberController")
    public SubscriberController subscriberController(SubscriberWrapper subscriberWrapper) {
        return new SubscriberController(subscriberWrapper);
    }

    @Bean(name = "commentController")
    @ConditionalOnMissingBean(name = "commentController")
    public CommentController commentController(CommentWrapper commentWrapper) {
        return new CommentController(commentWrapper);
    }

    @Bean(name = "categoryController")
    @ConditionalOnMissingBean(name = "categoryController")
    public CategoryController categoryController(CategoryWrapper categoryWrapper) {
        return new CategoryController(categoryWrapper);
    }

    @Bean(name = "pageController")
    @ConditionalOnMissingBean(name = "pageController")
    public PageController pageController(PageWrapper pageWrapper) {
        return new PageController(pageWrapper);
    }

    @Bean(name = "blogController")
    @ConditionalOnMissingBean(name = "blogController")
    public BlogController blogController(PageWrapper pageWrapper) {
        return new BlogController(pageWrapper);
    }

    @Bean(name = "hookController")
    @ConditionalOnMissingBean(name = "hookController")
    public HookController hookController(HookWrapper hookWrapper) {
        return new HookController(hookWrapper);
    }

    @Bean(name = "themeController")
    @ConditionalOnMissingBean(name = "themeController")
    public ThemeController themeController(ThemeWrapper themeWrapper) {
        return new ThemeController(themeWrapper);
    }

    @Bean(name = "moduleController")
    @ConditionalOnMissingBean(name = "moduleController")
    public ModuleController moduleController(ModuleWrapper moduleWrapper) {
        return new ModuleController(moduleWrapper);
    }

    @Bean(name = "modulepropertyController")
    @ConditionalOnMissingBean(name = "modulepropertyController")
    public ModulepropertyController modulepropertyController(ModulePropWrapper modulePropWrapper) {
        return new ModulepropertyController(modulePropWrapper);
    }

    @Bean(name = "moduletypeController")
    @ConditionalOnMissingBean(name = "moduletypeController")
    public ModuletypeController moduletypeController(ModuleTypeWrapper moduleTypeWrapper) {
        return new ModuletypeController(moduleTypeWrapper);
    }

    @Bean(name = "staticmoduleController")
    @ConditionalOnMissingBean(name = "staticmoduleController")
    public StaticmoduleController staticmoduleController(StaticModuleContentWrapper staticModuleContentWrapper) {
        return new StaticmoduleController(staticModuleContentWrapper);
    }

    @Bean(name = "platformController")
    @ConditionalOnMissingBean(name = "platformController")
    public PlatformController platformController(PlatformWrapper platformWrapper) {
        return new PlatformController(platformWrapper);
    }

    @Bean(name = "sitepropController")
    @ConditionalOnMissingBean(name = "sitepropController")
    public SitepropController sitepropController(SitePropWrapper sitePropWrapper) {
        return new SitepropController(sitePropWrapper);
    }

    @Bean(name = "roleController")
    @ConditionalOnMissingBean(name = "roleController")
    public RoleController roleController(RoleWrapper roleWrapper) {
        return new RoleController(roleWrapper);
    }

    @Bean(name = "permissionController")
    @ConditionalOnMissingBean(name = "permissionController")
    public PermissionController permissionController(PermissionWrapper permissionWrapper) {
        return new PermissionController(permissionWrapper);
    }

    @Bean(name = "rolesrightController")
    @ConditionalOnMissingBean(name = "rolesrightController")
    public RolesrightController rolesrightController(PermissionWrapper permissionWrapper) {
        return new RolesrightController(permissionWrapper);
    }

    @Bean(name = "authorController")
    @ConditionalOnMissingBean(name = "authorController")
    public AuthorController authorController(UserWrapper userWrapper) {
        return new AuthorController(userWrapper);
    }

    @Bean(name = "languageController")
    @ConditionalOnMissingBean(name = "languageController")
    public LanguageController languageController(LangWrapper langWrapper) {
        return new LanguageController(langWrapper);
    }

    @Bean(name = "cmsmoduleController")
    @ConditionalOnMissingBean(name = "cmsmoduleController")
    public CmsmoduleController cmsmoduleController(CmsModuleWrapper cmsModuleWrapper) {
        return new CmsmoduleController(cmsModuleWrapper);
    }

    @Bean(name = "cmslogController")
    @ConditionalOnMissingBean(name = "cmslogController")
    public CmslogController cmslogController(CmsLogWrapper cmsLogWrapper) {
        return new CmslogController(cmsLogWrapper);
    }

    @Bean(name = "galleryController")
    @ConditionalOnMissingBean(name = "galleryController")
    public GalleryController galleryController(GalleryWrapper galleryWrapper) {
        return new GalleryController(galleryWrapper);
    }

    @Bean(name = "festivalController")
    @ConditionalOnMissingBean(name = "festivalController")
    public FestivalController festivalController(FestivalWrapper festivalWrapper) {
        return new FestivalController(festivalWrapper);
    }

    @Bean(name = "homepageController")
    @ConditionalOnMissingBean(name = "homepageController")
    public HomepageController homepageController(SiteRepository siteRepository,
                                                 CategoryRepository categoryRepository,
                                                 ThemeRepository themeRepository,
                                                 ModuleRepository moduleRepository,
                                                 PlatformRepository platformRepository,
                                                 HookRepository hookRepository,
                                                 org.springframework.jdbc.core.JdbcTemplate jdbcTemplate,
                                                 ViewRenderer viewRenderer,
                                                 org.hashtagcms.admin.baseoperations.UserOperations userOperations) {
        return new HomepageController(siteRepository, categoryRepository, themeRepository, moduleRepository,
                platformRepository, hookRepository, jdbcTemplate, viewRenderer, userOperations);
    }

    @Bean(name = "layoutController")
    @ConditionalOnMissingBean(name = "layoutController")
    public LayoutController layoutController(ViewRenderer viewRenderer) {
        return new LayoutController(viewRenderer);
    }

    @Bean(name = "settingController")
    @ConditionalOnMissingBean(name = "settingController")
    public SettingController settingController(ViewRenderer viewRenderer) {
        return new SettingController(viewRenderer);
    }

    @Bean(name = "localizationController")
    @ConditionalOnMissingBean(name = "localizationController")
    public LocalizationController localizationController(ViewRenderer viewRenderer) {
        return new LocalizationController(viewRenderer);
    }

    @Bean(name = "ajaxController")
    @ConditionalOnMissingBean(name = "ajaxController")
    public AjaxController ajaxController(org.springframework.context.ApplicationContext applicationContext,
                                        org.hashtagcms.admin.service.PermissionService permissionService,
                                        org.hashtagcms.admin.baseoperations.UserOperations userOperations,
                                        SiteRepository siteRepository) {
        return new AjaxController(applicationContext, permissionService, userOperations, siteRepository);
    }

    @Bean(name = "oauthController")
    @ConditionalOnMissingBean(name = "oauthController")
    public OauthController oauthController(ViewRenderer viewRenderer,
                                          org.hashtagcms.admin.service.PermissionService permissionService,
                                          org.hashtagcms.admin.baseoperations.UserOperations userOperations) {
        return new OauthController(viewRenderer, permissionService, userOperations);
    }
}
