package org.hashtagcms.frontend.render;

import org.hashtagcms.api.dto.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The head's generator, canonical and hreflang tags, and links at the canonical address (PHP getMetaContent). */
class PageRendererCanonicalTest {

    private PageRenderer renderer;
    private MockHttpServletRequest request;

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
        ReflectionTestUtils.setField(helper, "themeAssets", "assets/fe/plaintheme");
        renderer = new PageRenderer(engine, helper);
        ReflectionTestUtils.setField(renderer, "contextPath", "");
        request = new MockHttpServletRequest("GET", "/example");
        request.setServerName("localhost");
        request.setServerPort(8082);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    private static ContentResponse page(String lang, String platform, String metaCanonical) {
        ThemeData theme = new ThemeData();
        theme.setDirectory("plaintheme");
        theme.setSkeleton("<main><a href=\"x\">%{cms.hook.MAIN}%</a></main>");
        theme.setHooks(List.of());
        LangData l = new LangData();
        l.setIsoCode(lang);
        PlatformData p = new PlatformData();
        p.setLinkRewrite(platform);
        Html html = Html.builder().head(Head.builder().meta(CategoryMeta.builder().metaCanonical(metaCanonical).build()).build()).build();
        return ContentResponse.builder().html(html).metaData(MetaData.builder().theme(theme).lang(l).platform(p).build()).build();
    }

    private static ConfigData config(String... langs) {
        java.util.List<LangData> list = new java.util.ArrayList<>();
        long id = 1;
        for (String code : langs) {
            LangData l = new LangData();
            l.setId(id++);
            l.setIsoCode(code);
            list.add(l);
        }
        PlatformData web = new PlatformData();
        web.setId(1);
        web.setLinkRewrite("web");
        SiteTitleData site = new SiteTitleData();
        site.setDomain("localhost");
        CategoryAllData home = new CategoryAllData();
        home.setLinkRewrite("/");
        return ConfigData.builder().site(site).lang(list).platformData(List.of(web))
                .defaultData(DefaultData.builder().langId(1).platformId(1).categoryId(1).category(home).build()).build();
    }

    private String render(ContentResponse page, ConfigData config, String path) {
        Map<String, Object> extras = new HashMap<>();
        extras.put(PageRenderer.CONFIG_DATA, config);
        extras.put(PageRenderer.CANONICAL_PATH, path);
        return renderer.render(page, extras);
    }

    @Test
    void theGeneratorTagIsPrintedAsInPhp() {
        assertThat(render(page("en", "web", null), config("en"), "example"))
                .contains("<meta name=\"generator\" content=\"HashtagCMS (https://www.hashtagcms.org/)\">");
    }

    @Test
    void theShortUrlIsCanonicalAndAOneLanguageSiteHasNoHreflang() {
        String html = render(page("en", "web", null), config("en"), "example");
        assertThat(html).contains("<link rel=\"canonical\" href=\"http://localhost:8082/example\">");
        assertThat(html).doesNotContain("hreflang");
    }

    @Test
    void aPageNumberAboveOneIsKept() {
        request.setParameter("page", "2");
        assertThat(render(page("en", "web", null), config("en"), "blog"))
                .contains("<link rel=\"canonical\" href=\"http://localhost:8082/blog?page=2\">");
    }

    @Test
    void hreflangLinksListEveryLanguage() {
        String html = render(page("hi", "web", null), config("en", "hi"), "example");
        assertThat(html).contains("<link rel=\"canonical\" href=\"http://localhost:8082/hi/web/example\">");
        assertThat(html).contains("<link rel=\"alternate\" hreflang=\"en\" href=\"http://localhost:8082/example\">");
        assertThat(html).contains("<link rel=\"alternate\" hreflang=\"hi\" href=\"http://localhost:8082/hi/web/example\">");
        assertThat(html).contains("<link rel=\"alternate\" hreflang=\"x-default\" href=\"http://localhost:8082/example\">");
    }

    @Test
    void aCanonicalUrlSetInTheAdminWins() {
        assertThat(render(page("en", "web", "/somewhere-else"), config("en", "hi"), "example"))
                .contains("<link rel=\"canonical\" href=\"http://localhost:8082/somewhere-else\">")
                .doesNotContain("hreflang");
        assertThat(render(page("en", "web", "https://other.example.org/x"), config("en"), "example"))
                .contains("<link rel=\"canonical\" href=\"https://other.example.org/x\">");
    }

    @Test
    void withoutASiteConfigTheLoadDataAnswerIsUsed() {
        ContentResponse p = page("en", "web", null);
        p.getMetaData().setCanonicalUrl("https://api.example.org/example");
        assertThat(renderer.render(p, Map.of())).contains("<link rel=\"canonical\" href=\"https://api.example.org/example\">");
    }
}
