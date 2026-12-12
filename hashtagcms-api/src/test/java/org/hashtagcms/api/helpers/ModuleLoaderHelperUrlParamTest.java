package org.hashtagcms.api.helpers;

import org.hashtagcms.api.dto.LoadDataRequest;
import org.hashtagcms.api.dto.LoadedModule;
import org.hashtagcms.api.dto.ModuleLoaderContext;
import org.hashtagcms.api.keygenerators.strategies.DefaultLoadDataCacheKeyStrategy;
import org.hashtagcms.core.model.Module;
import org.hashtagcms.support.httpclient.HttpClientRequestExecutor;
import org.hashtagcms.support.resilience4j.CircuitBreakerUtils;
import org.hashtagcms.support.util.PlaceholderResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * How a module's service gets its arguments, as PHP's ServiceModuleLoader / UrlServiceModuleLoader /
 * QueryServiceModuleLoader: URL query, then service_params, then (UrlService) the visitor's data_key_map values,
 * then (QueryService param) the first query row. GET sends them in the query string, POST as the body.
 */
class ModuleLoaderHelperUrlParamTest {

    private final ModuleLoaderHelper helper = new ModuleLoaderHelper();
    private final HttpClientRequestExecutor executor = mock(HttpClientRequestExecutor.class);

    @BeforeEach
    void setUp() throws Exception {
        PlaceholderResolver resolver = mock(PlaceholderResolver.class);
        when(resolver.resolve(anyString())).thenAnswer(a -> a.getArgument(0));
        ReflectionTestUtils.setField(helper, "placeholderResolver", resolver);
        ReflectionTestUtils.setField(helper, "circuitBreakerUtils", mock(CircuitBreakerUtils.class));
        ReflectionTestUtils.setField(helper, "httpClientRequestExecutor", executor);
        when(executor.execute(anyString(), any(), anyString(), any(), any(), any(), any())).thenReturn("[]");
    }

    private void call(String type, String method, String url, String keyMap, String serviceParams,
                      Map<String, Object> visitor, Map<String, ?> extra) throws Exception {
        Module module = new Module();
        module.setId(25L);
        module.setAlias("M");
        module.setDataType(type);
        module.setMethodType(method);
        module.setDataKeyMap(keyMap);
        module.setServiceParams(serviceParams);
        LoadedModule loaded = new LoadedModule();
        loaded.setAlias("M");
        loaded.setId(25L);
        ModuleLoaderContext ctx = ModuleLoaderContext.builder()
                .queryParameters(Map.of("site_id", 1L, "lang_id", 1L))
                .requestParameters(visitor).build();
        helper.callModuleService(loaded, module, ctx, url, extra);
    }

    @Test
    void urlServiceTakesTheVisitorsValue() throws Exception {
        call("UrlService", "GET", "https://x/list?page=2&limit=:limit", "limit", null, Map.of("limit", "10"), null);
        verify(executor).execute(anyString(), eq(HttpMethod.GET), eq("https://x/list"), isNull(),
                eq(Map.of("page", "2", "limit", "10")), isNull(), any());
    }

    @Test
    void urlServiceAddsAKeyTheUrlDoesNotHave() throws Exception {
        call("UrlService", "GET", "https://x/list", "limit,q", null, Map.of("limit", "10", "q", "a b"), null);
        verify(executor).execute(anyString(), eq(HttpMethod.GET), eq("https://x/list"), isNull(),
                eq(Map.of("limit", "10", "q", "a b")), isNull(), any());
    }

    @Test
    void urlServiceLeavesOutAKeyTheVisitorDidNotSend() throws Exception {
        call("UrlService", "GET", "https://x/list?page=2&limit=5", "limit", null, Map.of(), null);
        verify(executor).execute(anyString(), eq(HttpMethod.GET), eq("https://x/list"), isNull(),
                eq(Map.of("page", "2")), isNull(), any());
    }

    @Test
    void urlServiceVisitorBeatsServiceParamsAndUrl() throws Exception {
        call("UrlService", "GET", "https://x/list?limit=1", "limit", "limit=2&sort=new", Map.of("limit", "3"), null);
        verify(executor).execute(anyString(), eq(HttpMethod.GET), eq("https://x/list"), isNull(),
                eq(Map.of("limit", "3", "sort", "new")), isNull(), any());
    }

    @Test
    void urlServicePostSendsEverythingAsTheBody() throws Exception {
        call("UrlService", "POST", "https://x/list?page=2", "limit", null, Map.of("limit", "10"), null);
        verify(executor).execute(anyString(), eq(HttpMethod.POST), eq("https://x/list"), isNull(), isNull(),
                eq(Map.of("page", "2", "limit", "10")), any());
    }

    @Test
    void serviceIgnoresTheVisitor() throws Exception {
        call("Service", "GET", "https://x/list?limit=4", null, null, Map.of("limit", "99"), null);
        verify(executor).execute(anyString(), eq(HttpMethod.GET), eq("https://x/list"), isNull(),
                eq(Map.of("limit", "4")), isNull(), any());
    }

    @Test
    void queryServiceSendsTheFirstRowAndNoServiceParams() throws Exception {
        call("QueryService", "GET", "https://x/user?fields=all", null, "ignored=1", Map.of("id", "99"),
                Map.of("id", 3, "name", "Ann"));
        verify(executor).execute(anyString(), eq(HttpMethod.GET), eq("https://x/user"), isNull(),
                eq(Map.of("fields", "all", "id", "3", "name", "Ann")), isNull(), any());
    }

    @Test
    void queryArgsAreThePagesContextValuesOnly() {
        ModuleLoaderContext ctx = ModuleLoaderContext.builder()
                .queryParameters(Map.of("site_id", 1L, "link_rewrite", "my-post"))
                .requestParameters(Map.of("link_rewrite", "other", "x", "1")).build();
        assertThat(helper.getArgsMap(new Module(), ctx)).isEqualTo(Map.of("site_id", 1L, "link_rewrite", "my-post"));
    }

    @Test
    void loadDataCacheKeyFollowsQuery() {
        DefaultLoadDataCacheKeyStrategy s = new DefaultLoadDataCacheKeyStrategy();
        LoadDataRequest r = LoadDataRequest.builder().site("htcms").lang("en").platform("web").category("example").build();
        String none = s.generateKey("dev", null, null, r, List.of(), Map.of());
        String ten = s.generateKey("dev", null, null, r, List.of(), Map.of("limit", "10"));
        String five = s.generateKey("dev", null, null, r, List.of(), Map.of("limit", "5"));
        assertThat(none).isEqualTo(s.generateKey("dev", null, null, r, List.of(), Map.of("lang", "en")));
        assertThat(ten).isNotEqualTo(none).isNotEqualTo(five)
                .isEqualTo(s.generateKey("dev", null, null, r, List.of(), Map.of("limit", "10", "site", "htcms")));
    }

    @Test
    void loadDataCacheKeyIgnoresParamsNoUrlServiceReads() {
        DefaultLoadDataCacheKeyStrategy s = new DefaultLoadDataCacheKeyStrategy(() -> java.util.Set.of("limit"));
        LoadDataRequest r = LoadDataRequest.builder().site("htcms").lang("en").platform("web").category("example").build();
        String none = s.generateKey("dev", null, null, r, List.of(), Map.of());
        assertThat(s.generateKey("dev", null, null, r, List.of(), Map.of("utm", "x", "junk", "1"))).isEqualTo(none);
        assertThat(s.generateKey("dev", null, null, r, List.of(), Map.of("limit", "10", "utm", "x")))
                .isEqualTo(s.generateKey("dev", null, null, r, List.of(), Map.of("limit", "10")))
                .isNotEqualTo(none);
    }
}
