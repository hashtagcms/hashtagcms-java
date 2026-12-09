package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.cmsmodel.*;
import org.hashtagcms.admin.service.ViewRenderer;
import org.hashtagcms.support.config.DataWhere;
import org.hashtagcms.core.model.Category;
import org.hashtagcms.core.model.Site;
import org.hashtagcms.core.model.Theme;
import org.hashtagcms.core.repo.jparepos.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.ui.ConcurrentModel;
import org.springframework.ui.Model;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminControllersConfigurationTest {

    @Mock private CategoryWrapper categoryWrapper;
    @Mock private PageWrapper pageWrapper;
    @Mock private HookWrapper hookWrapper;
    @Mock private ThemeWrapper themeWrapper;
    @Mock private ModuleWrapper moduleWrapper;
    @Mock private ModulePropWrapper modulePropWrapper;
    @Mock private ModuleTypeWrapper moduleTypeWrapper;
    @Mock private StaticModuleContentWrapper staticModuleContentWrapper;
    @Mock private PlatformWrapper platformWrapper;
    @Mock private SitePropWrapper sitePropWrapper;
    @Mock private RoleWrapper roleWrapper;
    @Mock private PermissionWrapper permissionWrapper;
    @Mock private UserWrapper userWrapper;
    @Mock private LangWrapper langWrapper;
    @Mock private CmsModuleWrapper cmsModuleWrapper;
    @Mock private CmsLogWrapper cmsLogWrapper;
    @Mock private GalleryWrapper galleryWrapper;
    @Mock private FestivalWrapper festivalWrapper;
    @Mock private CityWrapper cityWrapper;
    @Mock private CurrencyWrapper currencyWrapper;
    @Mock private ZoneWrapper zoneWrapper;
    @Mock private ContactWrapper contactWrapper;
    @Mock private SubscriberWrapper subscriberWrapper;
    @Mock private CommentWrapper commentWrapper;

    @Mock private SiteRepository siteRepository;
    @Mock private CategoryRepository categoryRepository;
    @Mock private ThemeRepository themeRepository;
    @Mock private ModuleRepository moduleRepository;
    @Mock private PlatformRepository platformRepository;
    @Mock private ViewRenderer viewRenderer;

    @Test
    void testBatch1ControllersConfiguration() {
        CategoryController categoryController = new CategoryController(categoryWrapper);
        categoryController.configure();
        assertThat(categoryController.getDataFields()).contains("id", "lang.name as name", "link_rewrite", "publish_status");
        assertThat(categoryController.getDataWith()).contains("lang");
        assertThat(categoryController.getActionFields()).contains("edit", "delete");

        PageController pageController = new PageController(pageWrapper);
        pageController.configure();
        assertThat(pageController.getDataFields()).contains("id", "lang.name as name", "category.link_rewrite as category");
        assertThat(pageController.getDataWith()).contains("lang", "category", "platform");
        assertThat(pageController.getDataWhere()).contains(new DataWhere("content_type", "=", "page"));
        assertThat(pageController.getActionFields()).contains("edit", "delete");

        BlogController blogController = new BlogController(pageWrapper);
        blogController.configure();
        assertThat(blogController.getDataFields()).contains("id", "lang.name as name");
        assertThat(blogController.getDataWhere()).contains(new DataWhere("content_type", "=", "blog"));

        HookController hookController = new HookController(hookWrapper);
        hookController.configure();
        assertThat(hookController.getDataFields()).contains("id", "name", "alias", "direction");
        assertThat(hookController.getActionFields()).contains("edit", "delete");

        ThemeController themeController = new ThemeController(themeWrapper);
        themeController.configure();
        assertThat(themeController.getDataFields()).contains("id", "name", "alias", "directory");
        assertThat(themeController.getMinResults()).isEqualTo(1);
        assertThat(themeController.getActionFields()).contains("edit", "delete");
    }

    @Test
    void testBatch2ControllersConfiguration() {
        ModuleController moduleController = new ModuleController(moduleWrapper);
        moduleController.configure();
        assertThat(moduleController.getDataFields()).contains("id", "name", "alias", "view_name", "data_type");
        assertThat(moduleController.getActionFields()).contains("edit", "delete");

        ModulepropertyController modulepropertyController = new ModulepropertyController(modulePropWrapper);
        modulepropertyController.configure();
        assertThat(modulepropertyController.getDataFields()).contains("id", "name", "lang.value as value", "group", "module.alias");
        assertThat(modulepropertyController.getDataWith()).contains("lang", "module", "platform");

        ModuletypeController moduletypeController = new ModuletypeController(moduleTypeWrapper);
        moduletypeController.configure();
        assertThat(moduletypeController.getDataFields()).contains("id", "name", "label", "publish_status");

        StaticmoduleController staticmoduleController = new StaticmoduleController(staticModuleContentWrapper);
        staticmoduleController.configure();
        assertThat(staticmoduleController.getDataFields()).contains("id", "lang.title as title", "alias");
        assertThat(staticmoduleController.getDataWith()).contains("lang");

        PlatformController platformController = new PlatformController(platformWrapper);
        platformController.configure();
        assertThat(platformController.getDataFields()).contains("id", "name", "link_rewrite");
        assertThat(platformController.getDataWith()).contains("site");
        assertThat(platformController.getMinResults()).isEqualTo(1);

        SitepropController sitepropController = new SitepropController(sitePropWrapper);
        sitepropController.configure();
        assertThat(sitepropController.getDataFields()).contains("id", "name", "value", "platform.name", "group_name");
        assertThat(sitepropController.getDataWith()).contains("platform");
    }

    @Test
    void testBatch3ControllersConfiguration() {
        RoleController roleController = new RoleController(roleWrapper);
        roleController.configure();
        assertThat(roleController.getDataFields()).contains("id", "name", "label");

        PermissionController permissionController = new PermissionController(permissionWrapper);
        permissionController.configure();
        assertThat(permissionController.getDataFields()).contains("id", "name", "label");

        RolesrightController rolesrightController = new RolesrightController(permissionWrapper);
        rolesrightController.configure();
        assertThat(rolesrightController.getDataFields()).contains("id", "name", "label");

        AuthorController authorController = new AuthorController(userWrapper);
        authorController.configure();
        assertThat(authorController.getDataFields()).contains("id", "name", "user_type", "roles.name as role", "email");
        assertThat(authorController.getDataWith()).contains("roles");
        assertThat(authorController.getMinResults()).isEqualTo(1);
    }

    @Test
    void testBatch4ControllersConfiguration() {
        LanguageController languageController = new LanguageController(langWrapper);
        languageController.configure();
        assertThat(languageController.getDataFields()).contains("id", "name", "iso_code", "language_code");
        assertThat(languageController.getMinResults()).isEqualTo(1);

        CmsmoduleController cmsmoduleController = new CmsmoduleController(cmsModuleWrapper);
        cmsmoduleController.configure();
        assertThat(cmsmoduleController.getDataFields()).contains("id", "name", "sub_title", "controller_name");

        CmslogController cmslogController = new CmslogController(cmsLogWrapper);
        cmslogController.configure();
        assertThat(cmslogController.getDataFields()).contains("id", "user.name", "module.name", "record_id", "action_performed");
        assertThat(cmslogController.getDataWith()).contains("user", "module");
        assertThat(cmslogController.getActionFields()).isEmpty(); // read-only

        GalleryController galleryController = new GalleryController(galleryWrapper);
        galleryController.configure();
        assertThat(galleryController.getDataFields()).contains(
                "id",
                Map.of("label", "image", "key", "path", "isImage", true, "width", "50"),
                "media_type",
                "group_name",
                Map.of("label", "Tags", "key", "tag.name", "showAllScopes", true),
                "media_key"
        );
        assertThat(galleryController.getDataWith()).contains("tag");

        FestivalController festivalController = new FestivalController(festivalWrapper);
        festivalController.configure();
        assertThat(festivalController.getDataFields()).contains("id", "name",
                Map.of("label", "Image", "key", "image", "isImage", true), "body_css", "start_date", "end_date");
    }

    @Test
    void testUtilityControllers() {
        org.springframework.context.ApplicationContext appCtx =
                org.mockito.Mockito.mock(org.springframework.context.ApplicationContext.class);
        org.hashtagcms.admin.service.PermissionService permissionService =
                org.mockito.Mockito.mock(org.hashtagcms.admin.service.PermissionService.class);
        org.hashtagcms.admin.baseoperations.UserOperations userOperations =
                org.mockito.Mockito.mock(org.hashtagcms.admin.baseoperations.UserOperations.class);
        org.hashtagcms.core.repo.jparepos.SiteRepository siteRepository =
                org.mockito.Mockito.mock(org.hashtagcms.core.repo.jparepos.SiteRepository.class);

        AjaxController ajaxController = new AjaxController(appCtx, permissionService, userOperations, siteRepository);
        MockHttpSession session = new MockHttpSession();

        var langResp = ajaxController.setLanguage(5L, session);
        assertThat(langResp.getBody()).containsEntry("success", true);
        assertThat(session.getAttribute("admin_language_id")).isEqualTo(5L);

        // setSiteId's site-access check only applies once there's a real user id;
        // this smoke test isn't about authorization (see AjaxControllerSetSiteIdTest
        // for that), so represent "no specific user" the same way production code
        // does for an unauthenticated context: getUserId() returning null.
        when(userOperations.getUserId()).thenReturn(null);
        var siteResp = ajaxController.setSiteId(10L, session);
        assertThat(siteResp.getBody()).containsEntry("success", true);
        assertThat(session.getAttribute("admin_site_id")).isEqualTo(10L);

        // getInfo: denied without read permission (PHP: checkPolicy('read', ...)).
        when(userOperations.getUserId()).thenReturn(7L);
        when(permissionService.canAccess(7L, "category")).thenReturn(false);
        var deniedResp = ajaxController.getInfo("category", 42L);
        assertThat(deniedResp.getBody()).containsEntry("error", true);
        assertThat(deniedResp.getStatusCode().value()).isEqualTo(403);

        // getInfo: with permission, dispatches to <model>Controller.getByIdData(id).
        when(permissionService.canAccess(7L, "category")).thenReturn(true);
        CategoryController categoryController = new CategoryController(categoryWrapper);
        CategoryController spyController = org.mockito.Mockito.spy(categoryController);
        org.mockito.Mockito.doReturn(Map.of("results", Map.of("id", 42L, "name", "Home")))
                .when(spyController).getByIdData(42L);
        when(appCtx.getBean("categoryController")).thenReturn(spyController);

        var infoResp = ajaxController.getInfo("category", 42L);
        assertThat(infoResp.getBody()).containsKey("results");
        @SuppressWarnings("unchecked")
        Map<String, Object> results = (Map<String, Object>) infoResp.getBody().get("results");
        assertThat(results).containsEntry("id", 42L);

        // getInfo: unknown model -> error (no such controller bean).
        when(permissionService.canAccess(7L, "widget")).thenReturn(true);
        when(appCtx.getBean("widgetController"))
                .thenThrow(new org.springframework.beans.factory.NoSuchBeanDefinitionException("widgetController"));
        var unknownResp = ajaxController.getInfo("widget", 1L);
        assertThat(unknownResp.getBody()).containsEntry("error", true);
        assertThat(unknownResp.getStatusCode().value()).isEqualTo(404);

        Model model = new ConcurrentModel();
        when(viewRenderer.view(anyString())).thenAnswer(inv -> "views/be/modern/" + inv.getArgument(0));
        when(viewRenderer.render(anyString(), anyMap(), any(Model.class))).thenReturn("rendered_view");

        LayoutController layoutController = new LayoutController(viewRenderer);
        assertThat(layoutController.index(model)).isEqualTo("rendered_view");


        SettingController settingController = new SettingController(viewRenderer);
        assertThat(settingController.index(model)).isEqualTo("rendered_view");

        LocalizationController localizationController = new LocalizationController(viewRenderer);
        assertThat(localizationController.index(model)).isEqualTo("rendered_view");

        when(viewRenderer.getActiveAdminSiteId()).thenReturn(1L);
        Site site = new Site();
        site.setId(1L);
        site.setCategoryId(2L);
        site.setThemeId(3L);
        when(siteRepository.findById(1L)).thenReturn(Optional.of(site));
        when(categoryRepository.findById(2L)).thenReturn(Optional.of(new Category()));
        when(themeRepository.findById(3L)).thenReturn(Optional.of(new Theme()));
        // HomepageController now scopes platforms/modules to the site (PHP parity).
        when(moduleRepository.findAllBySiteId(1L)).thenReturn(List.of());
        when(platformRepository.findAllBySiteId(1L)).thenReturn(List.of());
        when(siteRepository.findAll()).thenReturn(List.of(site));

        HomepageController homepageController = new HomepageController(
                siteRepository, categoryRepository, themeRepository, moduleRepository, platformRepository, viewRenderer
        );
        assertThat(homepageController.index(model)).isEqualTo("rendered_view");

        SiteController siteController = new SiteController();
        org.springframework.test.util.ReflectionTestUtils.setField(siteController, "siteRepository", siteRepository);
        assertThat(siteController.getSitesForUsers().getBody()).extracting(r -> r.get("id")).containsExactly(site.getId());
        assertThat(siteController.allSites().getBody()).extracting(r -> r.get("id")).containsExactly(site.getId());
    }
}
