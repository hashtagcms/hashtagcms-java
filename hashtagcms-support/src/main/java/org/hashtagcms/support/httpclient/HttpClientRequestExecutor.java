package org.hashtagcms.support.httpclient;

import tools.jackson.core.JacksonException;
import org.hashtagcms.support.config.Constants;
import org.hashtagcms.support.exceptions.ApiException;
import org.hashtagcms.support.exceptions.CustomServiceException;
import org.hashtagcms.support.exceptions.ErrorCode;
import org.hashtagcms.support.httpclient.httpmethod.HttpRequestMethod;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.apache.http.Header;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpUriRequest;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.util.EntityUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;

import java.net.URISyntaxException;
import java.util.List;
import java.util.Map;

@lombok.extern.slf4j.Slf4j
@Component
public class HttpClientRequestExecutor {

    @Autowired
    @Qualifier(Constants.HTTP_METHODS_MAP)
    private Map<HttpMethod, HttpRequestMethod> httpCallMethods;

    private HttpUriRequest getHttpUriRequest(final HttpMethod methodType, final String url,
                                             final List<Header> headers,
                                             final Map<String, String> params,
                                             final Object payload) throws URISyntaxException, JacksonException {
        HttpRequestMethod requestMethod = httpCallMethods.get(methodType);
        if (requestMethod == null) {
            throw new IllegalArgumentException(String.format("Http method [%s] is not supported.", methodType.name()));
        }
        return requestMethod.createRequestObject(url, headers, params, payload);
    }

    @CircuitBreaker(name = "#p0")
    @Retry(name = "#p0")
    public String execute(final String cbType,
                          final HttpMethod methodType,
                          final String url,
                          final List<Header> headerList,
                          final Map<String, String> queryParams,
                          final Object payload,
                          final CloseableHttpClient httpClient) throws Exception {
        HttpUriRequest request = getHttpUriRequest(methodType, url, headerList, queryParams, payload);
        try (CloseableHttpResponse httpResponse = httpClient.execute(request)) {
            String responseString = EntityUtils.toString(httpResponse.getEntity());
            EntityUtils.consume(httpResponse.getEntity());
            if (httpResponse.getStatusLine().getStatusCode() < 299 && httpResponse.getStatusLine().getStatusCode() >= 200) {
              return responseString;
            }
            throw new ApiException(ErrorCode.EXTERNAL_SERVICE_ERROR,
                    String.format("Error with message -> %s, uri -> %s, headers -> %s and statusCode %s",
                            responseString, url, headerList, httpResponse.getStatusLine().getStatusCode()));
        } catch (Exception ex) {

            String errMessage = ex instanceof ApiException
                    ? ex.getMessage()
                    : String.format("Error with message -> %s, uri -> %s, headers -> %s",
                    ex.getMessage(), url, headerList);

            log.warn("HTTP exception occurred: {}", errMessage, ex);
            throw new CustomServiceException(ex.getMessage(), ex);
        }
    }
}
