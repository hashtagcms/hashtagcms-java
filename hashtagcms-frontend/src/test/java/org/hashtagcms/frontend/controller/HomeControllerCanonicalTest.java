package org.hashtagcms.frontend.controller;

import org.hashtagcms.api.dto.CategoryAllData;
import org.hashtagcms.api.dto.CategoryData;
import org.hashtagcms.api.dto.ConfigData;
import org.hashtagcms.api.dto.ContentResponse;
import org.hashtagcms.api.dto.DefaultData;
import org.hashtagcms.api.dto.LangData;
import org.hashtagcms.api.dto.LoadDataRequest;
import org.hashtagcms.api.dto.MetaData;
import org.hashtagcms.api.dto.PlatformData;
import org.hashtagcms.api.dto.SiteTitleData;
import org.hashtagcms.api.gateway.ContentGateway;
import org.hashtagcms.api.spi.LoadDataProvider;
import org.hashtagcms.frontend.render.PageRenderer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * One address per page (PHP CanonicalUrlTest): /en/web/example is 301'd to /example when en and web are the site's
 * defaults, other spellings of the prefix go to the canonical one, and a URL without a language is in the site's own
 * default language.
 */
class HomeControllerCanonicalTest {

    private LoadDataProvider loadDataProvider;
    private PageRenderer pageRenderer;
    private HomeController controller;

    @BeforeEach
    void setUp() throws Exception {
        loadDataProvider = mock(LoadDataProvider.class);
        pageRenderer = mock(PageRenderer.class);
        ContentGateway content = mock(ContentGateway.class);
        var siteResolver = new org.hashtagcms.frontend.web.SiteResolver(content, "", "ctx-1");
        controller = new HomeController(loadDataProvider, pageRenderer, content, siteResolver);
        ReflectionTestUtils.setField(controller, "defaultPlatform", "web");
        ReflectionTestUtils.setField(controller, "defaultLang", "en");
        ReflectionTestUtils.setField(controller, "defaultStoreId", "1");

        when(content.siteCount()).thenReturn(-1); // ctx-1 is taken as the site
        when(content.isLanguage(any(), eq("en"))).thenReturn(true);
        when(content.isLanguage(any(), eq("hi"))).thenReturn(true);
        when(content.isPlatform(any(), eq("web"))).thenReturn(true);
        when(content.isPlatform(any(), eq("android"))).thenReturn(true);

        CategoryData cat = CategoryData.builder().requiredLogin((byte) 0).build();
        ContentResponse resp = ContentResponse.builder().metaData(MetaData.builder().category(cat).build()).build();
        when(loadDataProvider.loadData(any(), any(), any(), anyBoolean())).thenReturn(resp);
        when(pageRenderer.render(any(), any(), anyBoolean())).thenReturn("RENDERED");
        config(1);
    }

    /** Site config: en (1) and hi (2), web (1) and android (2); the default language is {@code defaultLangId}. */
    private void config(long defaultLangId) {
        LangData en = new LangData();
        en.setId(1);
        en.setIsoCode("en");
        LangData hi = new LangData();
        hi.setId(2);
        hi.setIsoCode("hi");
        PlatformData web = new PlatformData();
        web.setId(1);
        web.setLinkRewrite("web");
        PlatformData android = new PlatformData();
        android.setId(2);
        android.setLinkRewrite("android");
        SiteTitleData site = new SiteTitleData();
        site.setDomain("localhost");
        CategoryAllData home = new CategoryAllData();
        home.setId(1L);
        home.setLinkRewrite("/");
        DefaultData defaults = DefaultData.builder().langId(defaultLangId).platformId(1).categoryId(1).category(home).build();
        ConfigData config = ConfigData.builder().site(site).defaultData(defaults).lang(List.of(en, hi))
                .platformData(List.of(web, android)).build();
        when(loadDataProvider.getSiteConfig(any(), anyBoolean())).thenReturn(config);
    }

    private static MockHttpServletRequest get(String path) {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", path);
        req.setServletPath(path);
        req.setServerName("localhost");
        req.setServerPort(8082);
        return req;
    }

    private ResponseEntity<String> open(MockHttpServletRequest req) {
        String path = req.getServletPath().substring(1);
        String[] parts = path.split("/", 2);
        return controller.path(parts[0], parts.length > 1 ? parts[1] : null, null, req);
    }

    @Test
    void theDefaultPrefixIsRedirectedToTheShortUrl() {
        assertRedirect(open(get("/en/web/example")), "http://localhost:8082/example");
        assertRedirect(open(get("/en/example")), "http://localhost:8082/example");
        assertRedirect(open(get("/web/example")), "http://localhost:8082/example");
        assertRedirect(open(get("/en/web")), "http://localhost:8082/");
        assertRedirect(open(get("/example/")), "http://localhost:8082/example");
    }

    @Test
    void theRedirectKeepsTheQueryStringAndTheContextPath() {
        MockHttpServletRequest req = get("/en/web/blog");
        req.setContextPath("/hashtag-cms");
        req.setQueryString("page=2&utm_source=news");
        assertRedirect(open(req), "http://localhost:8082/hashtag-cms/blog?page=2&utm_source=news");
    }

    @Test
    void anotherLanguageKeepsBothSegments() {
        assertThat(open(get("/hi/web/example")).getStatusCode().value()).isEqualTo(200);
        assertRedirect(open(get("/hi/example")), "http://localhost:8082/hi/web/example");
        assertThat(open(get("/en/android/example")).getStatusCode().value()).isEqualTo(200);
        assertRedirect(open(get("/android/example")), "http://localhost:8082/en/android/example");
    }

    @Test
    void theShortUrlIsServed() {
        assertThat(open(get("/example")).getStatusCode().value()).isEqualTo(200);
    }

    @Test
    void aFormPostAHeaderLanguageOrATurnedOffRedirectIsNeverRedirected() {
        MockHttpServletRequest post = get("/en/web/example");
        post.setMethod("POST");
        assertThat(open(post).getStatusCode().value()).isEqualTo(200);

        MockHttpServletRequest header = get("/en/web/example");
        header.addHeader("x-lang", "en");
        assertThat(open(header).getStatusCode().value()).isEqualTo(200);

        ReflectionTestUtils.setField(controller, "redirectDefaultPrefix", false);
        assertThat(open(get("/en/web/example")).getStatusCode().value()).isEqualTo(200);
    }

    @Test
    void aUrlWithoutALanguageIsInTheSitesDefaultLanguage() throws Exception {
        config(2); // the site's default language is hi
        assertThat(open(get("/example")).getStatusCode().value()).isEqualTo(200);
        ArgumentCaptor<LoadDataRequest> cap = ArgumentCaptor.forClass(LoadDataRequest.class);
        verify(loadDataProvider, atLeastOnce()).loadData(cap.capture(), any(), any(), anyBoolean());
        assertThat(cap.getValue().getLang()).isEqualTo("hi");
        // and /hi/web/example is now the long form of it
        assertRedirect(open(get("/hi/web/example")), "http://localhost:8082/example");
    }

    @Test
    @SuppressWarnings("unchecked")
    void theCanonicalPathGoesToTheRenderer() {
        open(get("/blog/my-post"));
        ArgumentCaptor<Map<String, Object>> extras = ArgumentCaptor.forClass(Map.class);
        verify(pageRenderer).render(any(), extras.capture(), anyBoolean());
        assertThat(extras.getValue()).containsEntry(PageRenderer.CANONICAL_PATH, "blog/my-post");
    }

    private static void assertRedirect(ResponseEntity<String> response, String location) {
        assertThat(response.getStatusCode().value()).isEqualTo(301);
        assertThat(response.getHeaders().getFirst("Location")).isEqualTo(location);
    }
}
