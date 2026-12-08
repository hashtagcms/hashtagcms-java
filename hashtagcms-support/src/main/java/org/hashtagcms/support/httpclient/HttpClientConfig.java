package org.hashtagcms.support.httpclient;

import org.hashtagcms.support.config.Constants;
import org.apache.http.Header;
import org.apache.http.HttpHeaders;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.message.BasicHeader;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;

import java.util.ArrayList;
import java.util.List;

@Configuration
public class HttpClientConfig {

    @Bean(Constants.HTTP_CLIENT_BEAN)
    public CloseableHttpClient httpClient(final HttpClientVariables httpClientVariables,
                                          final org.springframework.beans.factory.ObjectProvider<ServiceUrlGuard> guardProvider) {
        final ServiceUrlGuard guard = guardProvider.getIfAvailable();
        final RequestConfig requestConfig = RequestConfig.custom()
                .setConnectTimeout(httpClientVariables.getConnectTimeout())
                .setConnectionRequestTimeout(httpClientVariables.getRequestTimeOut())
                .setSocketTimeout(httpClientVariables.getSocketTimeout())
                .build();

        Header acceptHeader = new BasicHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE);

        List<Header> defaultHeaders = new ArrayList<>();
        defaultHeaders.add(acceptHeader);

        return HttpClients.custom()
                .setMaxConnTotal(httpClientVariables.getMaxConnTotal())
                .setMaxConnPerRoute(httpClientVariables.getMaxConnPerRoute())
                .setDefaultRequestConfig(requestConfig)
                .setDefaultHeaders(defaultHeaders)
                .setRedirectStrategy(new GuardedRedirectStrategy(guard))
                .build();
    }


    /** Follows redirects as usual, but checks each target with {@link ServiceUrlGuard} first. */
    static final class GuardedRedirectStrategy extends org.apache.http.impl.client.DefaultRedirectStrategy {
        private final ServiceUrlGuard guard;

        GuardedRedirectStrategy(ServiceUrlGuard guard) {
            this.guard = guard;
        }

        @Override
        public java.net.URI getLocationURI(org.apache.http.HttpRequest request, org.apache.http.HttpResponse response,
                                           org.apache.http.protocol.HttpContext context) throws org.apache.http.ProtocolException {
            java.net.URI uri = super.getLocationURI(request, response, context);
            if (guard != null) {
                String reason = guard.refusal(uri.toString());
                if (reason != null) {
                    throw new org.apache.http.ProtocolException("Redirect refused: " + reason);
                }
            }
            return uri;
        }
    }
}
