package org.hashtagcms.frontend.render;

import org.hashtagcms.api.dto.ModuleData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The /example page's modules render as PHP's views do: data, an empty state, and the service error box. */
class ExampleViewsRenderTest {

    private SpringTemplateEngine engine;
    private FrontendHelper helper;

    @BeforeEach
    void setUp() {
        engine = new SpringTemplateEngine();
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        engine.setTemplateResolver(resolver);
        helper = new FrontendHelper();
        ReflectionTestUtils.setField(helper, "contextPath", "/hashtag-cms");
        TranslationService i18n = new TranslationService(new tools.jackson.databind.ObjectMapper());
        ReflectionTestUtils.setField(i18n, "defaultLocale", "en");
        i18n.load();
        ReflectionTestUtils.setField(helper, "translationService", i18n);
        ReflectionTestUtils.setField(helper, "locale", "en");
    }

    private String render(String view, String dataType, Object data, Object queryData) {
        Context ctx = new Context(Locale.ENGLISH);
        ctx.setVariable("data", data);
        ctx.setVariable("h", helper);
        ctx.setVariable("module", ModuleData.builder().id(7L).alias("M").dataType(dataType)
                .dataHandler("https://picsum.photos/v2/list?page=2&limit=5").queryData(queryData).build());
        return engine.process("views/fe/modern/example/" + view, ctx);
    }

    private static final List<Map<String, Object>> PICS = List.of(
            Map.of("download_url", "https://img/1.jpg", "author", "Ann <b>"),
            Map.of("download_url", "https://img/2.jpg", "author", "Bob"));

    @Test
    void customShowsTheDataTypeHeading() {
        assertThat(render("custom", "Custom", null, null)).contains("Custom Module");
    }

    @Test
    void queryListsCommentsOrSaysThereIsNoData() {
        String out = render("query", "Query", List.of(Map.of("name", "Zed", "comment", "Hi <there>")), null);
        assertThat(out).contains(">Z<").contains("Hi &lt;there&gt;").doesNotContain("Hi <there>");
        assertThat(render("query", "Query", List.of(), null)).contains("No data available");
    }

    @Test
    void serviceShowsPicturesOrTheErrorBox() {
        String out = render("service", "Service", PICS, null);
        assertThat(out).contains("src=\"https://img/1.jpg\"").contains("Ann &lt;b&gt;");
        assertThat(render("service", "Service", null, null)).contains("fa-exclamation-triangle");
    }

    @Test
    void queryServiceShowsQueryDataEvenWhenTheServiceFailed() {
        String out = render("queryservice", "QueryService", null, List.of(Map.of("name", "Facebook")));
        assertThat(out).contains("fa-exclamation-triangle").contains("&quot;name&quot; : &quot;Facebook&quot;")
                .contains("<code class=\"bg-blue-50 text-modern-blue px-2 py-0.5 rounded\">queryData</code>");
    }

    @Test
    void urlServiceCountsItemsAndLinksTheLimitExample() {
        String out = render("urlservice", "UrlService", PICS, null);
        assertThat(out).contains(">2<").contains("href=\"/hashtag-cms/example?limit=10\"")
                .contains("<code class=\"text-modern-blue font-bold\">limit</code>");
    }

    @Test
    void serviceLaterCarriesTheUrlAndScopesItsIdsToTheModule() {
        String out = render("service-later", "ServiceLater", null, null);
        assertThat(out).contains("id=\"serviceLater_7\"").contains("data-url=\"https://picsum.photos/v2/list?page=2&amp;limit=5\"")
                .contains("serviceLaterWrapper_7");
    }

    @Test
    void transHtmlEscapesTheTextButNotTheValues() {
        FrontendHelper h = new FrontendHelper();
        assertThat(h.transHtml("x", "a <b> :data and :dataKey", Map.of("data", "<code>d</code>", "dataKey", "K")))
                .isEqualTo("a &lt;b&gt; <code>d</code> and K");
    }
}
