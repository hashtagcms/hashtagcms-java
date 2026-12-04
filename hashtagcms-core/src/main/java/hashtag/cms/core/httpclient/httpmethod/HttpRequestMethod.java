package hashtag.cms.core.httpclient.httpmethod;


import com.fasterxml.jackson.core.JsonProcessingException;
import org.apache.http.Header;
import org.apache.http.client.methods.HttpUriRequest;

import java.net.URISyntaxException;
import java.util.List;
import java.util.Map;

public interface HttpRequestMethod {

    HttpUriRequest createRequestObject(String url,
                                       List<Header> headers,
                                       Map<String, String> params,
                                       Object payload) throws URISyntaxException, JsonProcessingException;
}
