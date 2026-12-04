package hashtag.cms.core.httpclient.httpmethod;

import com.fasterxml.jackson.core.JsonProcessingException;
import org.apache.http.Header;
import org.apache.http.client.methods.HttpDelete;
import org.apache.http.client.methods.HttpUriRequest;

import java.net.URISyntaxException;
import java.util.List;
import java.util.Map;

public class DeleteRequestMethod implements HttpRequestMethod {

    @Override
    public HttpUriRequest createRequestObject(String url, List<Header> headers, Map<String, String> params, Object payload) throws URISyntaxException, JsonProcessingException {
        HttpDelete delete = new HttpDelete(url);
        if (headers != null) {
            headers.forEach(delete::addHeader);
        }
        return delete;
    }

}
