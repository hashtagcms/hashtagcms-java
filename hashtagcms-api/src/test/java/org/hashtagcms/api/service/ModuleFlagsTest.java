package org.hashtagcms.api.service;

import org.hashtagcms.api.dto.*;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** PHP ModuleLoader/DataLoader parity for is_mandatory, is_seo_module and required_login. */
class ModuleFlagsTest {

    private static ModuleData module(Object data, int mandatory, int seo, int position) {
        return ModuleData.builder().data(data).isMandatory((byte) mandatory).isSeoModule((byte) seo).position(position).build();
    }

    private static ThemeData theme(ModuleData... modules) {
        HookDataWithModule hook = HookDataWithModule.builder().modules(List.of(modules)).build();
        ThemeData theme = new ThemeData();
        theme.setHooks(List.of(hook));
        return theme;
    }

    @Test
    void emptyMandatoryModuleMeansContentNotFound() {
        assertFalse(ModuleFlags.isContentFound(module(List.of(), 1, 0, 1)));
        assertFalse(ModuleFlags.isContentFound(module(Map.of(), 1, 0, 1)));
        assertTrue(ModuleFlags.isContentFound(module(List.of(Map.of("id", 1)), 1, 0, 1)));
        assertTrue(ModuleFlags.isContentFound(module(List.of(), 0, 0, 1)), "only mandatory modules count");
        assertTrue(ModuleFlags.isContentFound(module(null, 1, 0, 1)), "PHP only checks an empty array");
        assertTrue(ModuleFlags.isContentFound(module("", 1, 0, 1)));

        List<ModuleData> mods = ModuleFlags.modules(theme(module(List.of(Map.of("id", 1)), 0, 0, 1), module(List.of(), 1, 0, 2)));
        assertFalse(ModuleFlags.contentFound(mods));
    }

    @Test
    void loginRequiredByCategoryOrModuleRow() {
        CategoryData open = CategoryData.builder().requiredLogin((byte) 0).build();
        CategoryData locked = CategoryData.builder().requiredLogin((byte) 1).build();
        List<ModuleData> plain = List.of(module(List.of(Map.of("id", 1)), 0, 0, 1));
        List<ModuleData> loginPage = List.of(module(List.of(Map.of("required_login", 1)), 0, 1, 1));

        assertFalse(ModuleFlags.loginRequired(open, plain));
        assertTrue(ModuleFlags.loginRequired(locked, plain));
        assertTrue(ModuleFlags.loginRequired(open, loginPage));
        assertTrue(ModuleFlags.loginRequired(open, List.of(module(Map.of("requiredLogin", "1"), 0, 1, 1))));
    }

    @Test
    void aMembersOnlyRowInAListModuleDoesNotLockAPublicPage() {
        CategoryData open = CategoryData.builder().requiredLogin((byte) 0).build();
        ModuleData latestPosts = module(List.of(Map.of("id", 9, "required_login", 1)), 0, 0, 1);
        ModuleData publicStory = module(List.of(Map.of("id", 1, "required_login", 0)), 0, 1, 2);
        ModuleData secretStory = module(List.of(Map.of("id", 9, "required_login", 1)), 0, 1, 2);

        assertFalse(ModuleFlags.loginRequired(open, List.of(latestPosts, publicStory)));
        assertFalse(ModuleFlags.loginRequired(open, List.of(latestPosts)), "no SEO module: only the category decides");
        assertTrue(ModuleFlags.loginRequired(open, List.of(latestPosts, secretStory)));
    }

    @Test
    void firstSeoModuleWithDataDrivesTheHead() {
        Map<String, Object> row = new HashMap<>();
        row.put("id", 12);
        row.put("name", "Launch post");
        row.put("link_rewrite", "launch");
        row.put("active_key", "blog");
        row.put("meta_title", "Launch | Blog");
        row.put("meta_description", "");          // empty → category value
        row.put("meta_robots", "noindex");
        row.put("header_content", "<style>.x{}</style>");
        row.put("footer_content", "<script>1</script>");
        List<ModuleData> mods = ModuleFlags.modules(theme(
                module(List.of(), 0, 1, 1),                    // SEO but empty: skipped
                module(List.of(row), 0, 1, 2),
                module(List.of(Map.of("meta_title", "later")), 0, 1, 3)));

        Map<String, Object> seo = ModuleFlags.seoRow(mods);
        CategoryData cat = CategoryData.builder().title("Blog").metaDescription("Category description").build();
        Html html = ModuleFlags.html(cat, null, seo, null, "/fe/modern", "", "/fe/modern/img/favicon.png");

        assertEquals("Launch | Blog", html.getHead().getTitle());
        assertEquals("Category description", html.getHead().getMeta().getMetaDescription());
        assertEquals("noindex", html.getHead().getMeta().getMetaRobots());
        assertEquals(ModuleFlags.GENERATOR + "<style>.x{}</style>", html.getHead().getHeaderContent().getFirst().getHtml());
        assertEquals("<script>1</script>", html.getBody().getBodyFooter().getFooterContent().getFirst().getHtml());

        PageInfo page = ModuleFlags.pageInfo(seo);
        assertEquals(12L, page.getId());
        assertEquals("launch", page.getLinkRewrite());
        assertEquals("blog", page.getActiveKey());
        assertEquals("Launch post", page.getName());
    }

    @Test
    void withoutSeoModuleTheCategoryThenSiteFill_theHead() {
        CategoryData cat = CategoryData.builder().title("About").metaTitle("").build();
        Html html = ModuleFlags.html(cat, null, null, null, "/fe/modern", "", "/fe/modern/img/favicon.png");
        assertEquals("About", html.getHead().getTitle());
        assertEquals(ModuleFlags.DEFAULT_ROBOTS, html.getHead().getMeta().getMetaRobots());
        assertEquals(ModuleFlags.GENERATOR, html.getHead().getHeaderContent().getFirst().getHtml());

        SiteData site = new SiteData();
        site.setTitle("My Site");
        assertEquals("My Site", ModuleFlags.html(CategoryData.builder().build(), site, null, null, "", "", "").getHead().getTitle());

        PageInfo none = ModuleFlags.pageInfo(null);
        assertEquals(-1L, none.getId());
        assertEquals("", none.getLinkRewrite());
    }

    /** PHP getHtmlMetaData: generator, theme, category, then SEO HTML, with the asset paths filled in. */
    @Test
    void theHeadAndFooterAreTheThemesThenTheCategorysThenTheSeoModules() {
        ThemeData theme = ThemeData.builder().directory("modern")
                .headerContent("<link href=\"%{css_path}%/app.css?v=%{version}%\">").footerContent("<script src=\"%{js_path}%/app.js\"></script>")
                .skeleton("<img src=\"%{image_path}%/logo.png\">%{cms.hook.header}%").build();
        CategoryData cat = CategoryData.builder().title("Blog")
                .headerContent("<meta name=\"c\">").footerContent("<i>c</i>").build();
        Map<String, Object> seo = new HashMap<>();
        seo.put("header_content", "<meta name=\"s\">");
        seo.put("footer_content", "<i>s</i>");

        Html html = ModuleFlags.html(cat, null, seo, theme, "/assets/fe/modern", "7", "/assets/fe/modern/img/favicon.png");

        assertEquals(ModuleFlags.GENERATOR + "<link href=\"/assets/fe/modern/css/app.css?v=7\"><meta name=\"c\"><meta name=\"s\">",
                html.getHead().getHeaderContent().getFirst().getHtml());
        assertEquals("<script src=\"/assets/fe/modern/js/app.js\"></script><i>c</i><i>s</i>",
                html.getBody().getBodyFooter().getFooterContent().getFirst().getHtml());
        assertEquals("<img src=\"/assets/fe/modern/img/logo.png\">%{cms.hook.header}%", html.getBody().getBodyContent().getSkeleton());
        assertEquals("shortcut icon", html.getHead().getLinks().getFirst().getRel());
        assertEquals("/assets/fe/modern/img/favicon.png", html.getHead().getLinks().getFirst().getHref());
    }

    /** PHP ModuleResource: the data source for ServiceLater modules and in a local environment, the SQL only there. */
    @Test
    void theModulesDataSourceIsSentAsPhpSendsIt() {
        java.util.function.Function<String, ModuleData> module = type -> ModuleData.builder().dataType(type)
                .dataHandler("select 1").dataKeyMap("site_id").methodType("GET").serviceParams("a=1")
                .queryStatement("select 2").queryAs("q").build();

        ModuleData query = ModuleFlags.exposeAsPhp(module.apply("Query"), false);
        assertNull(query.getDataHandler());
        assertNull(query.getDataKeyMap());
        assertNull(query.getMethodType());
        assertNull(query.getQueryStatement());

        ModuleData later = ModuleFlags.exposeAsPhp(module.apply("ServiceLater"), false);
        assertEquals("select 1", later.getDataHandler());
        assertEquals("GET", later.getMethodType());
        assertNull(later.getQueryStatement());

        ModuleData local = ModuleFlags.exposeAsPhp(module.apply("Query"), true);
        assertEquals("select 1", local.getDataHandler());
        assertEquals("select 2", local.getQueryStatement());
    }
}
