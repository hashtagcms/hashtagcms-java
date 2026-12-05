package org.hashtagcms.support.httpclient.httpmethod;

import org.apache.http.Header;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpUriRequest;
import org.apache.http.client.utils.URIBuilder;

import java.net.URISyntaxException;
import java.util.List;
import java.util.Map;

public class GetRequestMethod implements HttpRequestMethod {


    @Override
    public HttpUriRequest createRequestObject(String url, List<Header> headers, Map<String, String> params, Object payload) throws URISyntaxException {
        URIBuilder builder = new URIBuilder(url);

        if (params != null) {
            params.forEach(builder::setParameter);
        }

        HttpGet get = new HttpGet(builder.build());
        if (headers != null) {
            headers.forEach(get::addHeader);
        }

        return get;
    }
}
