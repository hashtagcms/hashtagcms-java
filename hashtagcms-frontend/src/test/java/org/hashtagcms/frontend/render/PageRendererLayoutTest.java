package org.hashtagcms.frontend.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.hashtagcms.api.dto.ContentResponse;
import org.hashtagcms.api.dto.HookDataWithModule;
import org.hashtagcms.api.dto.LangData;
import org.hashtagcms.api.dto.MetaData;
import org.hashtagcms.api.dto.ModuleData;
import org.hashtagcms.api.dto.ThemeData;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

/**
 * A theme can own the whole document ({@code _layout_/index}) and its 404 page, and an application can add variables to every template with a
 * {@link PageModelContributor}; a theme without them keeps the built-in document.
 */
class PageRendererLayoutTest {

    private PageRenderer renderer;

    private static final PageModelContributor MARK = new PageModelContributor() {
        @Override
        public Map<String, Object> forPage(MetaData meta) {
            return Map.of("pageMark", "from-contributor");
        }

        @Override
        public Map<String, Object> forModule(ModuleData module, MetaData meta) {
            return Map.of("greeting", "hello from the contributor,");
        }
    };

    @BeforeEach
    void setUp() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCacheable(false);
        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);

        FrontendHelper helper = new FrontendHelper();
        ReflectionTestUtils.setField(helper, "contextPath", "");
        ReflectionTestUtils.setField(helper, "themeAssets", "assets/fe/layouttheme");
        renderer = new PageRenderer(engine, helper);
        ReflectionTestUtils.setField(renderer, "contextPath", "");
        renderer.setContributors(List.of(MARK));
    }

    private ContentResponse page(String directory) {
        ModuleData module = ModuleData.builder().alias("HELLO").viewName("hello").dataType("Custom").data("world").position(1).build();
        HookDataWithModule hook = HookDataWithModule.builder().placeholder("%{cms.hook.MAIN}%").modules(List.of(module)).build();
        ThemeData theme = new ThemeData();
        theme.setDirectory(directory);
        theme.setSkeleton("<main>%{cms.hook.MAIN}%</main>");
        theme.setHeaderContent("<link rel=\"stylesheet\" href=\"%{css_path}%/app.css\">");
        theme.setFooterContent("<script src=\"%{js_path}%/app.js\"></script>");
        theme.setBodyClass("cg-body");
        theme.setHooks(List.of(hook));
        LangData lang = new LangData();
        lang.setIsoCode("en");
        lang.setIsRtl((byte) 0);
        return ContentResponse.builder().metaData(MetaData.builder().theme(theme).lang(lang).build()).build();
    }

    @Test
    void aThemeWithALayoutOwnsTheWholeDocument() {
        String html = flat(renderer.render(page("layouttheme")));

        assertTrue(html.contains("<html lang=\"en\" dir=\"ltr\">"), html);
        assertTrue(html.contains("<div id=\"wrap\"><div id='__hashtagcms__'></div><main><p class=\"hello\">hello from the contributor, world</p></main></div>"), html);
        assertTrue(html.contains("<meta name=\"mark\" content=\"from-contributor\">"), "the page contributor's variable reaches the layout");
        assertTrue(html.contains("<link rel=\"stylesheet\" href=\"/assets/fe/layouttheme/css/app.css\">"), "asset placeholders are filled in the head content");
        assertTrue(html.contains("<script src=\"/assets/fe/layouttheme/js/app.js\"></script>"), html);
        assertTrue(html.contains("<body class=\"cg-body\">"), html);
        assertTrue(html.contains("<span id=\"css\">/assets/fe/layouttheme/css</span>"), html);
        assertTrue(html.contains("<i id=\"bc\"><div id='__hashtagcms__'></div><main><p class=\"hello\">hello from the contributor, world</p></main></i>"), "bodyContent is the body (the modern theme's name for it): " + html);
        assertTrue(html.contains("<b id=\"lc\">en</b>"), "langCode is the ISO code; lang stays the language object like in every module template: " + html);
    }

    /** The templates end with a newline: compare without line breaks. */
    private static String flat(String html) {
        return html.replace("\n", "");
    }

    @Test
    void aThemeWithoutALayoutKeepsTheBuiltInDocument() {
        String html = flat(renderer.render(page("plaintheme")));

        assertTrue(html.startsWith("<!DOCTYPE html><html lang=\"en\" dir=\"ltr\">"), html);
        assertTrue(html.contains("<main><p class=\"hello\">world</p></main>"), "no contributor greeting is invented for a module that does not use it: " + html);
        assertTrue(html.contains("href=\"/assets/fe/plaintheme/css/app.css\""), html);
    }

    @Test
    void theBuiltInDocumentCarriesTheRequestCsrfToken() {
        var request = new org.springframework.mock.web.MockHttpServletRequest();
        request.setAttribute(org.springframework.security.web.csrf.CsrfToken.class.getName(),
                new org.springframework.security.web.csrf.DefaultCsrfToken("X-CSRF-TOKEN", "_csrf", "tok-123"));
        org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
                new org.springframework.web.context.request.ServletRequestAttributes(request));
        try {
            String html = flat(renderer.render(page("plaintheme")));
            assertTrue(html.contains("<meta name=\"csrf-token\" content=\"tok-123\">"), html);
            assertTrue(!html.contains("%{csrf_token}%"), html);
        } finally {
            org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
        }
    }

    @Test
    void outsideARequestTheCsrfPlaceholderIsEmptied() {
        String html = flat(renderer.render(page("plaintheme")));
        assertTrue(html.contains("<meta name=\"csrf-token\" content=\"\">"), html);
    }

    @Test
    void theNotFoundPageComesFromTheTheme() {
        String html = renderer.renderNotFound("no-such", "layouttheme");

        assertNotNull(html);
        assertEquals("<h1 class=\"nf\">Gone: no-such / from-contributor</h1>", html.trim());
    }

    @Test
    void noNotFoundTemplateMeansNullSoTheControllerFallsBack() {
        assertNull(renderer.renderNotFound("no-such", "plaintheme"));
        assertNull(renderer.renderNotFound("no-such", null));
    }

    @Test
    void seoValuesFromTheApiReachTheLayout() {
        ContentResponse response = page("layouttheme");
        org.hashtagcms.api.dto.CategoryMeta meta = org.hashtagcms.api.dto.CategoryMeta.builder()
                .metaDescription("Say \"hi\"").metaRobots("noindex").metaCanonical("https://x.test/a").build();
        org.hashtagcms.api.dto.Head head = org.hashtagcms.api.dto.Head.builder().title("SEO title").meta(meta)
                .headerContent(List.of(org.hashtagcms.api.dto.HtmlContent.builder().order(1).html("<style id=\"seo\"></style>").build()))
                .build();
        org.hashtagcms.api.dto.Body body = org.hashtagcms.api.dto.Body.builder()
                .bodyFooter(org.hashtagcms.api.dto.BodyFooter.builder()
                        .footerContent(List.of(org.hashtagcms.api.dto.HtmlContent.builder().order(1).html("<script id=\"seo-js\"></script>").build()))
                        .build())
                .build();
        response.setHtml(org.hashtagcms.api.dto.Html.builder().head(head).body(body).build());

        String html = flat(renderer.render(response));

        assertTrue(html.contains("<title>SEO title</title>"), html);
        assertTrue(html.contains("<meta name=\"description\" content=\"Say &quot;hi&quot;\">"), html);
        assertTrue(html.contains("<meta name=\"robots\" content=\"noindex\">"), html);
        assertTrue(html.contains("<link rel=\"canonical\" href=\"https://x.test/a\">"), html);
        assertTrue(html.contains("<style id=\"seo\"></style>"), html);
        assertTrue(html.contains("<script id=\"seo-js\"></script>"), html);
    }

    @Test
    void theTextDirectionFollowsTheLanguage() {
        MetaData meta = new MetaData();
        LangData lang = new LangData();
        lang.setIsRtl((byte) 1);
        meta.setLang(lang);
        assertEquals("rtl", PageRenderer.textDirection(meta));
        lang.setIsRtl((byte) 0);
        assertEquals("ltr", PageRenderer.textDirection(meta));
        assertEquals("ltr", PageRenderer.textDirection(new MetaData()));
    }

}
