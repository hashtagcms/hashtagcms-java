package org.hashtagcms.frontend.remote;

import org.hashtagcms.api.dto.ConfigData;
import org.hashtagcms.api.dto.ContentResponse;
import org.hashtagcms.api.dto.LoadDataRequest;
import org.hashtagcms.support.exceptions.ResourceNotFoundException;
import org.hashtagcms.frontend.config.FrontendDataProperties;
import org.hashtagcms.frontend.spi.RemoteLoadDataProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.HashMap;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** The API's answers are kept for guests, refreshed by cacheDown, and a 404 is the theme's 404. */
class RemoteLoadDataProviderTest {

    private static final String PAGE = page("hi");

    private static String page(String name) {
        return "{\"isContentFound\":true,\"metaData\":{\"page\":{\"name\":\"" + name + "\"}}}";
    }

    private static String name(ContentResponse r) {
        return r.getMetaData().getPage().getName();
    }

    private final StubApi api = new StubApi();
    private final RemoteLoadDataProvider provider;

    @SuppressWarnings("unchecked")
    RemoteLoadDataProviderTest() {
        ObjectProvider<CacheManager> cm = mock(ObjectProvider.class);
        when(cm.getIfAvailable()).thenReturn(new ConcurrentMapCacheManager());
        provider = new RemoteLoadDataProvider(api, new FrontendCache(cm, true), new FrontendDataProperties());
    }

    @AfterEach
    void reset() {
        SecurityContextHolder.clearContext();
        RequestContextHolder.resetRequestAttributes();
    }

    private static LoadDataRequest request(String category) {
        return LoadDataRequest.builder().site("htcms").lang("en").platform("web").category(category).storeId("1").build();
    }

    private ContentResponse load(String category, boolean cacheDown) throws Exception {
        return provider.loadData(request(category), List.of(), new HashMap<>(), cacheDown);
    }

    private long loadDataCalls() {
        return api.calls.stream().filter(c -> c.path().equals(ApiClient.LOAD_DATA)).count();
    }

    @Test
    void aGuestsPageIsFetchedOnceThenServedFromTheCopy() throws Exception {
        api.answer(ApiClient.LOAD_DATA, 200, PAGE);
        assertThat(name(load("about", false))).isEqualTo("hi");
        assertThat(name(load("about", false))).isEqualTo("hi");
        assertThat(loadDataCalls()).isEqualTo(1);
        assertThat(api.calls.get(0).params()).containsEntry("site", "htcms").containsEntry("category", "about")
                .containsEntry("lang", "en").containsEntry("platform", "web").containsEntry("storeId", "1");
    }

    @Test
    void cacheDownFetchesAgainAndRefreshesTheCopy() throws Exception {
        api.answer(ApiClient.LOAD_DATA, 200, PAGE);
        load("about", false);
        api.answer(ApiClient.LOAD_DATA, 200, page("new"));
        assertThat(name(load("about", true))).isEqualTo("new");
        assertThat(name(load("about", false))).isEqualTo("new");
        assertThat(loadDataCalls()).isEqualTo(2);
    }

    @Test
    void signedInVisitorsAndFormPostsAlwaysGetFreshData() throws Exception {
        api.answer(ApiClient.LOAD_DATA, 200, PAGE);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "u", null, AuthorityUtils.createAuthorityList("ROLE_USER")));
        load("about", false);
        load("about", false);
        SecurityContextHolder.clearContext();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest("POST", "/about")));
        load("about", false);
        assertThat(loadDataCalls()).isEqualTo(3);
    }

    @Test
    void aVisitorSignedInThroughTheApiSendsTheirToken() throws Exception {
        api.answer(ApiClient.LOAD_DATA, 200, PAGE);
        load("about", false);
        assertThat(api.last().bearer()).isNull();
        SecurityContextHolder.getContext().setAuthentication(new org.hashtagcms.frontend.security.ApiSignInToken(
                new org.hashtagcms.frontend.security.VisitorPrincipal(8L, "Ann", "a@b.co", "Visitor"), 8L, "1|abc"));
        load("profile", false);
        assertThat(api.last().bearer()).isEqualTo("1|abc");
    }

    @Test
    void notFoundIsA404AndNothingIsKept() throws Exception {
        api.answer(ApiClient.LOAD_DATA, 404, "{\"message\":\"Category not found\"}");
        assertThatThrownBy(() -> load("nope", false)).isInstanceOf(ResourceNotFoundException.class);
        api.answer(ApiClient.LOAD_DATA, 500, "{}");
        assertThatThrownBy(() -> load("nope", false)).isInstanceOf(IllegalStateException.class);
        api.answer(ApiClient.LOAD_DATA, 200, "{\"isContentFound\":false}");
        load("blog/missing", false);
        load("blog/missing", false);
        assertThat(loadDataCalls()).isEqualTo(4);
    }

    @Test
    void theSiteConfigIsKeptBySiteLangAndPlatform() {
        api.answer(ApiClient.SITE_CONFIGS, 200, "{\"lang\":[{\"isoCode\":\"en\"}]}");
        ConfigData first = provider.getSiteConfig(request("/"), false);
        provider.getSiteConfig(request("/"), false);
        assertThat(first.getLang()).hasSize(1);
        assertThat(api.calls).hasSize(1);
        provider.getSiteConfig(request("/"), true);
        assertThat(api.calls).hasSize(2);
    }
}
