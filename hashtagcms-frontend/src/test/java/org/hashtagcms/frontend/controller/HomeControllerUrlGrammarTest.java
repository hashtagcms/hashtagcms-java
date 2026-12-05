package org.hashtagcms.frontend.controller;

import org.hashtagcms.api.dto.CategoryData;
import org.hashtagcms.api.dto.ContentResponse;
import org.hashtagcms.api.dto.LoadDataRequest;
import org.hashtagcms.api.dto.MetaData;
import org.hashtagcms.api.spi.LoadDataProvider;
import org.hashtagcms.api.gateway.ContentGateway;
import org.hashtagcms.frontend.render.PageRenderer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Verifies the Laravel-style URL grammar {@code /[lang]/[platform]/<category…>}:
 * an optional leading language (by ISO code) and platform (by link-rewrite) are peeled
 * off, and the remainder becomes the category — so {@code /example}, {@code /web/example},
 * {@code /en/example}, {@code /en/web/example} resolve identically and {@code /hi/...}
 * switches the language. Deep category params are preserved.
 */
class HomeControllerUrlGrammarTest {

    private LoadDataProvider loadDataProvider;
    private PageRenderer pageRenderer;
    private ContentGateway content;
    private HomeController controller;
    private org.hashtagcms.frontend.web.SiteResolver siteResolver;

    @BeforeEach
    void setUp() throws Exception {
        loadDataProvider = mock(LoadDataProvider.class);
        pageRenderer = mock(PageRenderer.class);
        content = mock(ContentGateway.class);
        siteResolver = new org.hashtagcms.frontend.web.SiteResolver(content, "", "ctx-1");
        controller = new HomeController(loadDataProvider, pageRenderer, content, siteResolver);
        ReflectionTestUtils.setField(controller, "defaultPlatform", "web");
        ReflectionTestUtils.setField(controller, "defaultLang", "en");
        ReflectionTestUtils.setField(controller, "defaultStoreId", "1");

        // "en"/"hi" are languages; "web" is a platform; everything else is neither.
        when(content.isLanguage(any(), eq("en"))).thenReturn(true);
        when(content.isLanguage(any(), eq("hi"))).thenReturn(true);
        when(content.isPlatform(any(), eq("web"))).thenReturn(true);

        // Page loads fine (not login-required) and renders to a fixed string.
        CategoryData cat = CategoryData.builder().requiredLogin((byte) 0).build();
        ContentResponse resp = ContentResponse.builder().metaData(MetaData.builder().category(cat).build()).build();
        when(loadDataProvider.loadData(any(), any(), any(), anyBoolean())).thenReturn(resp);
        when(pageRenderer.render(any(), any())).thenReturn("RENDERED");
    }

    private LoadDataRequest capture(String p1, String rest) throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/" + p1 + (rest != null ? "/" + rest : ""));
        controller.path(p1, rest, null, req);
        ArgumentCaptor<LoadDataRequest> cap = ArgumentCaptor.forClass(LoadDataRequest.class);
        verify(loadDataProvider, atLeastOnce()).loadData(cap.capture(), any(), any(), anyBoolean());
        return cap.getValue();
    }

    @Test
    void shortForm_categoryOnly_usesDefaults() throws Exception {
        LoadDataRequest r = capture("example", null);
        assertThat(r.getLang()).isEqualTo("en");
        assertThat(r.getPlatform()).isEqualTo("web");
        assertThat(r.getCategory()).isEqualTo("example");
    }

    @Test
    void platformThenCategory() throws Exception {
        LoadDataRequest r = capture("web", "example");
        assertThat(r.getPlatform()).isEqualTo("web");
        assertThat(r.getLang()).isEqualTo("en");   // default
        assertThat(r.getCategory()).isEqualTo("example");
    }

    @Test
    void langThenCategory() throws Exception {
        LoadDataRequest r = capture("en", "example");
        assertThat(r.getLang()).isEqualTo("en");
        assertThat(r.getPlatform()).isEqualTo("web"); // default
        assertThat(r.getCategory()).isEqualTo("example");
    }

    @Test
    void fullForm_langPlatformCategory() throws Exception {
        LoadDataRequest r = capture("en", "web/example");
        assertThat(r.getLang()).isEqualTo("en");
        assertThat(r.getPlatform()).isEqualTo("web");
        assertThat(r.getCategory()).isEqualTo("example");
    }

    @Test
    void hindiForm_switchesLanguage() throws Exception {
        LoadDataRequest r = capture("hi", "web/example");
        assertThat(r.getLang()).isEqualTo("hi");
        assertThat(r.getPlatform()).isEqualTo("web");
        assertThat(r.getCategory()).isEqualTo("example");
    }

    @Test
    void deepCategoryParamsArePreserved() throws Exception {
        LoadDataRequest r = capture("en", "web/blog/2026/01/my-post");
        assertThat(r.getLang()).isEqualTo("en");
        assertThat(r.getPlatform()).isEqualTo("web");
        assertThat(r.getCategory()).isEqualTo("blog/2026/01/my-post");
    }

    @Test
    @SuppressWarnings("unchecked")
    void renderCategoryLoadsThatCategoryAndHandsTheModelToTheRenderer() throws Exception {
        when(pageRenderer.render(any(), any(), anyBoolean())).thenReturn("SHELL");
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/my/login");

        var response = controller.renderCategory("my", java.util.Map.of("pageView", "login"), req);

        ArgumentCaptor<LoadDataRequest> cap = ArgumentCaptor.forClass(LoadDataRequest.class);
        verify(loadDataProvider).loadData(cap.capture(), any(), any(), anyBoolean());
        assertThat(cap.getValue().getCategory()).isEqualTo("my");
        ArgumentCaptor<java.util.Map<String, Object>> extras = ArgumentCaptor.forClass(java.util.Map.class);
        verify(pageRenderer).render(any(), extras.capture(), anyBoolean());
        assertThat(extras.getValue()).containsEntry("pageView", "login");
        assertThat(response.getBody()).isEqualTo("SHELL");
    }

    @Test
    void emptyMandatoryModuleAnswers404() throws Exception {
        CategoryData cat = CategoryData.builder().requiredLogin((byte) 0).build();
        ContentResponse resp = ContentResponse.builder().metaData(MetaData.builder().category(cat).build())
                .isContentFound(false).build();
        when(loadDataProvider.loadData(any(), any(), any(), anyBoolean())).thenReturn(resp);
        when(pageRenderer.renderNotFound(any(), any())).thenReturn("THEMED 404");

        var result = controller.path("blog", "missing-post", null, new MockHttpServletRequest("GET", "/blog/missing-post"));
        assertThat(result.getStatusCode().value()).isEqualTo(404);
        assertThat(result.getBody()).isEqualTo("THEMED 404");

        ReflectionTestUtils.setField(controller, "mandatoryModuleCheck", false);
        assertThat(controller.path("blog", "missing-post", null, new MockHttpServletRequest("GET", "/blog/missing-post"))
                .getStatusCode().value()).isEqualTo(200);
    }

    @Test
    void moduleRowRequiringLoginRedirectsGuests() throws Exception {
        CategoryData cat = CategoryData.builder().requiredLogin((byte) 0).build();
        ContentResponse resp = ContentResponse.builder().metaData(MetaData.builder().category(cat).build())
                .isLoginRequired(true).build();
        when(loadDataProvider.loadData(any(), any(), any(), anyBoolean())).thenReturn(resp);

        var result = controller.path("account", null, null, new MockHttpServletRequest("GET", "/account"));
        assertThat(result.getStatusCode().value()).isEqualTo(302);
        assertThat(result.getHeaders().getFirst("Location")).contains("/login?redirect=");
    }
}
