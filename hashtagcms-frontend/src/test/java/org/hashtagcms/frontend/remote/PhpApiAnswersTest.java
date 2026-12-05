package org.hashtagcms.frontend.remote;

import org.hashtagcms.api.dto.ConfigData;
import org.hashtagcms.api.dto.ContentResponse;
import org.hashtagcms.frontend.render.PageHtml;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The PHP API's real answers (captured from a fresh PHP install, in {@code src/test/resources/php-api}) read into the
 * frontend's DTOs, so a frontend in {@code api} mode works with the PHP edition's API as well as the Java one.
 *
 * <p>PHP names some fields differently ({@code meta}, {@code body.content}, {@code langs}, {@code currencies} and so
 * on), sends {@code head.links} as a list, and sends an empty object as {@code []}.</p>
 */
class PhpApiAnswersTest {

    private final ApiClient api = new ApiClient(null, JsonMapper.builder().build(), "http://php.test/api/hashtagcms", "");

    private ApiClient.Response fixture(String name) throws IOException {
        try (InputStream in = getClass().getResourceAsStream("/php-api/" + name)) {
            assertThat(in).as(name).isNotNull();
            return new ApiClient.Response(200, new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"load-data-home.json", "load-data-blog.json", "load-data-blog-story.json", "load-data-contact.json"})
    void pageDataIsRead(String name) throws IOException {
        ContentResponse page = api.read(fixture(name), ContentResponse.class);

        // Both APIs report the blog listing as false (no mandatory module content); the frontend lists the posts.
        assertThat(page.getIsContentFound()).isEqualTo(!name.equals("load-data-blog.json"));
        assertThat(page.getMetaData()).as("PHP's 'meta'").isNotNull();
        assertThat(page.getMetaData().getSite().getContext()).isEqualTo("rexhashtagcms");
        assertThat(page.getMetaData().getLang().getIsoCode()).isEqualTo("en");
        assertThat(page.getMetaData().getPlatform().getLinkRewrite()).isEqualTo("web");
        assertThat(page.getMetaData().getCategory().getLinkRewrite()).isNotBlank();
        assertThat(page.getMetaData().getTheme().getDirectory()).isEqualTo("modern");
        assertThat(page.getMetaData().getTheme().getHooks()).isNotEmpty();
        assertThat(page.getMetaData().getTheme().getHooks().get(0).getModules()).isNotEmpty();
        assertThat(page.getHtml().getHead().getTitle()).isNotBlank();
        assertThat(page.getHtml().getHead().getLinks()).as("PHP's list of links").isNotEmpty();
        assertThat(page.getHtml().getBody().getBodyContent().getSkeleton()).as("PHP's 'body.content'").contains("%{cms.hook.");
        assertThat(page.getHtml().getBody().getBodyFooter().getFooterContent()).as("PHP's 'body.footer'").isNotEmpty();
    }

    @Test
    void theSiteConfigIsRead() throws IOException {
        ConfigData config = api.read(fixture("site-configs.json"), ConfigData.class);

        assertThat(config.getSite().getContext()).isEqualTo("rexhashtagcms");
        assertThat(config.getLang()).as("PHP's 'langs'").extracting("isoCode").contains("en");
        assertThat(config.getPlatformData()).as("PHP's 'platforms'").extracting("linkRewrite").contains("web");
        assertThat(config.getZone()).as("PHP's 'zones'").isNotEmpty();
        assertThat(config.getCurrency()).as("the site's currency from PHP's 'currencies'").isNotNull();
        // The seeded site links one currency (4), as in the Java API's answer.
        assertThat(config.getCurrency().getId()).isEqualTo(4L);
        assertThat(config.getCategories()).isNotEmpty();
        assertThat(config.getCountries()).isNotEmpty();
    }

    private static final java.util.List<String> PHP_BASE = java.util.List.of("/assets/hashtagcms/fe/modern");

    @Test
    void phpsFilledInAssetPathsGoBackToPlaceholdersAndTheThemeHtmlIsNotRepeated() throws IOException {
        ContentResponse page = api.read(fixture("load-data-home.json"), ContentResponse.class);
        String before = page.getMetaData().getTheme().getHeaderContent();

        PageHtml html = PageHtml.of(page, java.util.List.of());

        // Found from the default favicon's folder, with no candidates given.
        assertThat(html.themeHead()).contains("href=\"%{css_path}%/app.css\"").doesNotContain("/assets/hashtagcms");
        assertThat(html.themeFooter()).contains("src=\"%{js_path}%/app.js\"");
        assertThat(html.skeleton()).contains("%{cms.hook.");
        // The seeded home page has no category or SEO extras: PHP's merged head and footer were only the theme's.
        assertThat(html.headExtras()).isEmpty();
        assertThat(html.footerExtras()).isEmpty();
        assertThat(page.getMetaData().getTheme().getHeaderContent()).as("the answer is not changed").isEqualTo(before);
    }

    @Test
    void categoryExtrasAfterTheThemeHtmlAreKept() throws IOException {
        ContentResponse page = api.read(fixture("load-data-home.json"), ContentResponse.class);
        var head = page.getHtml().getHead().getHeaderContent().get(0);
        head.setHtml(head.getHtml() + "<script src=\"/assets/hashtagcms/fe/modern/js/extra.js\"></script>");
        page.getHtml().getHead().setLinks(null);

        assertThat(PageHtml.of(page, PHP_BASE).headExtras()).isEqualTo("<script src=\"%{js_path}%/extra.js\"></script>");
    }

    @Test
    void anOlderJavaAnswerWithOnlyTheExtrasReadsTheSame() {
        ContentResponse page = api.read(new ApiClient.Response(200,
                "{\"metaData\":{\"theme\":{\"directory\":\"modern\",\"headerContent\":\"<link href=\\\"%{css_path}%/a.css\\\">\"}},"
                        + "\"html\":{\"head\":{\"headerContent\":[{\"order\":1,\"html\":\"<meta name=\\\"x\\\">\"}]}}}"),
                ContentResponse.class);
        PageHtml html = PageHtml.of(page, PHP_BASE);
        assertThat(html.themeHead()).isEqualTo("<link href=\"%{css_path}%/a.css\">");
        assertThat(html.headExtras()).isEqualTo("<meta name=\"x\">");
    }

    /** The Java API writes PHP's names and still reads its own old ones. */
    @Test
    void theJavaApiWritesThePhpNames() throws Exception {
        JsonMapper mapper = JsonMapper.builder().build();
        org.hashtagcms.api.dto.SiteData site = new org.hashtagcms.api.dto.SiteData();
        site.setLangCount("2");
        ContentResponse page = ContentResponse.builder()
                .metaData(org.hashtagcms.api.dto.MetaData.builder().site(site).build())
                .html(org.hashtagcms.api.dto.Html.builder().body(org.hashtagcms.api.dto.Body.builder()
                        .bodyContent(org.hashtagcms.api.dto.BodyContent.builder().skeleton("s").build()).build()).build())
                .build();
        var json = mapper.readTree(mapper.writeValueAsString(page));
        assertThat(json.has("meta")).isTrue();
        assertThat(json.has("metaData")).isFalse();
        assertThat(json.at("/html/body/content/skeleton").asString()).isEqualTo("s");
        assertThat(json.at("/meta/site/langCount").isNumber()).isTrue();

        ConfigData config = ConfigData.builder()
                .currencies(java.util.List.of(org.hashtagcms.api.dto.CurrencyData.builder().id(4L).build()))
                .lang(java.util.List.of()).platformData(java.util.List.of()).zone(java.util.List.of()).build();
        var cj = mapper.readTree(mapper.writeValueAsString(config));
        assertThat(cj.has("langs") && cj.has("platforms") && cj.has("zones") && cj.has("currencies")).isTrue();
        assertThat(cj.has("currency") || cj.has("lang") || cj.has("zone") || cj.has("platformData")).isFalse();

        ContentResponse old = api.read(new ApiClient.Response(200,
                "{\"metaData\":{\"site\":{\"langCount\":\"1\"}},\"html\":{\"body\":{\"bodyContent\":{\"skeleton\":\"x\"}}}}"),
                ContentResponse.class);
        assertThat(old.getMetaData().getSite().getLangCount()).isEqualTo("1");
        assertThat(old.getHtml().getBody().getBodyContent().getSkeleton()).isEqualTo("x");
        ConfigData oldConfig = api.read(new ApiClient.Response(200, "{\"currency\":{\"id\":3},\"lang\":[]}"), ConfigData.class);
        assertThat(oldConfig.getCurrency().getId()).isEqualTo(3L);
        assertThat(oldConfig.getLang()).isEmpty();
    }
}
