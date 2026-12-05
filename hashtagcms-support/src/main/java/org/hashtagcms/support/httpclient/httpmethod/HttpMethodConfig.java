package org.hashtagcms.support.httpclient.httpmethod;

import org.hashtagcms.support.config.Constants;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;

import java.util.Map;

@Configuration
public class HttpMethodConfig {

    @Bean(name = Constants.HTTP_METHODS_MAP)
    public Map<HttpMethod, HttpRequestMethod> httpMethodHttpRequestMethodMap() {
        return Map.of(
                HttpMethod.GET, new GetRequestMethod()
        );
    }

}
