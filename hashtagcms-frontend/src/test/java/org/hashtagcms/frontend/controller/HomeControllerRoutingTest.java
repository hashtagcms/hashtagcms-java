package org.hashtagcms.frontend.controller;

import org.hashtagcms.api.dto.CategoryData;
import org.hashtagcms.api.dto.ContentResponse;
import org.hashtagcms.api.dto.LoadDataRequest;
import org.hashtagcms.api.dto.MetaData;
import org.hashtagcms.api.spi.LoadDataProvider;
import org.hashtagcms.support.exceptions.ErrorCode;
import org.hashtagcms.support.exceptions.ResourceNotFoundException;
import org.hashtagcms.api.gateway.ContentGateway;
import org.hashtagcms.frontend.render.PageRenderer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Routing as in PHP: domain map, x-lang / x-platform headers, per-category controllers and extra blog categories. */
class HomeControllerRoutingTest {

    private LoadDataProvider loadDataProvider;
    private PageRenderer pageRenderer;
    private HomeController controller;
    private org.hashtagcms.frontend.web.SiteResolver siteResolver;
    private CategoryData category;
    private ContentGateway content;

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
        when(content.isLanguage(any(), eq("en"))).thenReturn(true);
        when(content.isLanguage(any(), eq("hi"))).thenReturn(true);
        when(content.isPlatform(any(), eq("web"))).thenReturn(true);
        when(content.isPlatform(any(), eq("app"))).thenReturn(true);
        category = CategoryData.builder().requiredLogin((byte) 0).build();
        ContentResponse resp = ContentResponse.builder().metaData(MetaData.builder().category(category).build()).build();
        when(loadDataProvider.loadData(any(), any(), any(), anyBoolean())).thenReturn(resp);
        when(pageRenderer.render(any(), any(), anyBoolean())).thenReturn("RENDERED");
    }

    private LoadDataRequest lastRequest() throws Exception {
        ArgumentCaptor<LoadDataRequest> cap = ArgumentCaptor.forClass(LoadDataRequest.class);
        verify(loadDataProvider, atLeastOnce()).loadData(cap.capture(), any(), any(), anyBoolean());
        return cap.getValue();
    }

    @Test
    void knownLangAndPlatformHeadersPickThePage() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/example");
        req.addHeader("x-lang", "hi");
        req.addHeader("x-platform", "app");
        controller.path("example", null, null, req);
        assertThat(lastRequest().getLang()).isEqualTo("hi");
        assertThat(lastRequest().getPlatform()).isEqualTo("app");
    }

    @Test
    void unknownHeadersAreIgnored() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/example");
        req.addHeader("x-lang", "zz");
        req.addHeader("x-platform", "tv");
        controller.path("example", null, null, req);
        assertThat(lastRequest().getLang()).isEqualTo("en");
        assertThat(lastRequest().getPlatform()).isEqualTo("web");
    }

    @Test
    void theDomainMapFixesTheSiteForAHost() throws Exception {
        ReflectionTestUtils.setField(siteResolver, "domainsSpec", "dev.example.com=htcms, other.test = shop");
        // The mapped context is used only when a site has it (database mode, as in PHP).
        when(content.siteByContext("shop")).thenReturn(java.util.Optional.of(
                new org.hashtagcms.api.gateway.SiteRef(2L, "shop", "basic")));
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/example");
        req.setServerName("other.test");
        controller.path("example", null, null, req);
        assertThat(lastRequest().getSite()).isEqualTo("shop");

        assertThat(HomeController.domainContext("a.test=one", "A.TEST")).isEqualTo("one");
        assertThat(HomeController.domainContext("a.test=one", "b.test")).isNull();
        assertThat(HomeController.domainContext("", "a.test")).isNull();
    }

    @Test
    void controllerClassNameFollowsPhp() {
        assertThat(HomeController.controllerClassName("blog")).isEqualTo("BlogController");
        assertThat(HomeController.controllerClassName("my-shop")).isEqualTo("MyShopController");
        assertThat(HomeController.controllerClassName("ABOUT")).isEqualTo("AboutController");
    }

    @Test
    void aPageGoesToTheControllerNamedAfterItsFirstSegment() throws Exception {
        List<CmsPageController.Page> seen = new ArrayList<>();
        CmsPageController shop = (page, request) -> {
            seen.add(page);
            return ResponseEntity.ok("FROM SHOP");
        };
        ReflectionTestUtils.setField(controller, "pageControllers", Map.of("myShopController", shop));

        ResponseEntity<String> r = controller.path("my-shop", "list/2/red", null, new MockHttpServletRequest("GET", "/my-shop/list/2/red"));

        assertThat(r.getBody()).isEqualTo("FROM SHOP");
        assertThat(seen).containsExactly(new CmsPageController.Page("my-shop/list/2/red", "list", List.of("2", "red"), true));
    }

    @Test
    void theCategoryControllerNameWinsAndNullFallsBackToTheCms() throws Exception {
        category.setControllerName("Catalog");
        List<String> called = new ArrayList<>();
        ReflectionTestUtils.setField(controller, "pageControllers", Map.of(
                "shopController", (CmsPageController) (p, r) -> { called.add("shop"); return ResponseEntity.ok("SHOP"); },
                "catalog", (CmsPageController) (p, r) -> { called.add("catalog"); return null; }));

        ResponseEntity<String> r = controller.path("shop", null, null, new MockHttpServletRequest("GET", "/shop"));

        assertThat(called).containsExactly("catalog");
        assertThat(r.getBody()).isEqualTo("RENDERED");
    }

    @Test
    void aControllerCanServeAUrlWithNoCategoryAndRenderACmsPage() throws Exception {
        when(loadDataProvider.loadData(argThat(req -> req != null && "landing".equals(req.getCategory())), any(), any(), anyBoolean()))
                .thenThrow(new ResourceNotFoundException(ErrorCode.RESOURCE_NOT_FOUND, "no category"));
        CmsPageController landing = (page, request) -> {
            assertThat(page.found()).isFalse();
            // renders another CMS page with extra data; it is not dispatched again
            return controller.renderCategory("example", Map.of("promo", "x"), request);
        };
        ReflectionTestUtils.setField(controller, "pageControllers", Map.of("landingController", landing));

        ResponseEntity<String> r = controller.path("landing", null, null, new MockHttpServletRequest("GET", "/landing"));

        assertThat(r.getStatusCode().value()).isEqualTo(200);
        assertThat(r.getBody()).isEqualTo("RENDERED");
        assertThat(lastRequest().getCategory()).isEqualTo("example");
    }

    @Test
    void theBlogHomeListsTheLatestPostsThroughTheContentGateway() throws Exception {
        category.setLinkRewrite("blog");
        category.setId(9L);
        org.hashtagcms.api.dto.SiteData site = new org.hashtagcms.api.dto.SiteData();
        site.setId(1L);
        site.setContext("ctx-1");
        org.hashtagcms.api.dto.LangData lang = new org.hashtagcms.api.dto.LangData();
        lang.setId(2L);
        lang.setIsoCode("hi");
        org.hashtagcms.api.dto.PlatformData platform = new org.hashtagcms.api.dto.PlatformData();
        platform.setLinkRewrite("web");
        ContentResponse resp = ContentResponse.builder()
                .metaData(MetaData.builder().category(category).site(site).lang(lang).platform(platform).build()).build();
        when(loadDataProvider.loadData(any(), any(), any(), anyBoolean())).thenReturn(resp);
        List<Map<String, Object>> posts = List.of(Map.of("id", 3, "linkRewrite", "test-blog"));
        when(content.latestBlogs("ctx-1", "hi", "web", null, 10, 1)).thenReturn(posts);

        controller.path("blog", null, null, new MockHttpServletRequest("GET", "/blog"));

        // The extra categories (more_categories_on_blog_listing) are the API service's job: no category is passed.
        verify(content).latestBlogs("ctx-1", "hi", "web", null, 10, 1);
        ArgumentCaptor<Map<String, Object>> extras = ArgumentCaptor.forClass(Map.class);
        verify(pageRenderer).render(any(), extras.capture(), anyBoolean());
        assertThat(extras.getValue()).containsEntry("isBlogHome", true);
    }
}
