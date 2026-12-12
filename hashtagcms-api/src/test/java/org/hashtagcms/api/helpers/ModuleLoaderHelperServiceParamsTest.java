package org.hashtagcms.api.helpers;

import org.hashtagcms.api.dto.LoadedModule;
import org.hashtagcms.api.dto.ModuleLoaderContext;
import org.hashtagcms.core.model.Module;
import org.hashtagcms.support.httpclient.HttpClientRequestExecutor;
import org.hashtagcms.support.resilience4j.CircuitBreakerUtils;
import org.hashtagcms.support.util.PlaceholderResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** PHP getServiceModule / getUrlServiceModule merge a module's service_params into the call. */
class ModuleLoaderHelperServiceParamsTest {

    private final ModuleLoaderHelper helper = new ModuleLoaderHelper();
    private final HttpClientRequestExecutor executor = mock(HttpClientRequestExecutor.class);

    @BeforeEach
    void setUp() throws Exception {
        PlaceholderResolver resolver = mock(PlaceholderResolver.class);
        when(resolver.resolve(anyString())).thenAnswer(a -> a.getArgument(0));
        ReflectionTestUtils.setField(helper, "placeholderResolver", resolver);
        ReflectionTestUtils.setField(helper, "circuitBreakerUtils", mock(CircuitBreakerUtils.class));
        ReflectionTestUtils.setField(helper, "httpClientRequestExecutor", executor);
        when(executor.execute(anyString(), any(), anyString(), any(), any(), any(), any())).thenReturn("{}");
    }

    private Object call(String method, String serviceParams) throws Exception {
        Module module = new Module();
        module.setId(7L);
        module.setAlias("NEWS");
        module.setMethodType(method);
        module.setServiceParams(serviceParams);
        LoadedModule loaded = new LoadedModule();
        loaded.setAlias("NEWS");
        loaded.setId(7L);
        return helper.callModuleService(loaded, module, new ModuleLoaderContext(), "https://svc.test/news?lang=en");
    }

    @Test
    void getSendsServiceParamsInTheQueryString() throws Exception {
        call("GET", "limit=5&tag=top%20stories");
        verify(executor).execute(anyString(), eq(HttpMethod.GET), eq("https://svc.test/news"), isNull(),
                eq(Map.of("lang", "en", "limit", "5", "tag", "top stories")), isNull(), any());
    }

    @Test
    void postSendsServiceParamsAsTheBody() throws Exception {
        call("POST", "limit=5");
        // PHP Http::post($url, $args): the URL's own query goes into the body too.
        verify(executor).execute(anyString(), eq(HttpMethod.POST), eq("https://svc.test/news"), isNull(), isNull(),
                eq(Map.of("lang", "en", "limit", "5")), any());
    }

    @Test
    void noServiceParamsSendsOnlyTheUrlsQuery() throws Exception {
        call("GET", "  ");
        verify(executor).execute(anyString(), eq(HttpMethod.GET), eq("https://svc.test/news"), isNull(),
                eq(Map.of("lang", "en")), isNull(), any());
    }

    @Test
    void parsesLikePhpParseStr() {
        assertThat(ModuleLoaderHelper.parseServiceParams("a=1&&b=&c&=x&d=two%2Bthree"))
                .containsExactly(Map.entry("a", "1"), Map.entry("b", ""), Map.entry("c", ""), Map.entry("d", "two+three"));
        assertThat(ModuleLoaderHelper.parseServiceParams(null)).isEmpty();
    }
}
