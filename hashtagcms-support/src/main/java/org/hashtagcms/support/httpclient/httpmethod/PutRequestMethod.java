package org.hashtagcms.support.httpclient.httpmethod;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import org.apache.http.Header;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.client.methods.HttpPut;
import org.apache.http.client.methods.HttpUriRequest;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.StringEntity;

import java.net.URISyntaxException;
import java.util.List;
import java.util.Map;

public class PutRequestMethod implements HttpRequestMethod {
    @Override
    public HttpUriRequest createRequestObject(String url, List<Header> headers, Map<String, String> params, Object payload) throws URISyntaxException, JacksonException {
        HttpPut put = new HttpPut(url);
        ObjectMapper mapper = new ObjectMapper();

        if (payload != null) {
            StringEntity entity = new StringEntity(mapper.writeValueAsString(payload),
                    ContentType.APPLICATION_JSON);
            put.setEntity(entity);
        }

        if (headers != null) {
            headers.forEach(put::addHeader);
        }
        return put;
    }
}
