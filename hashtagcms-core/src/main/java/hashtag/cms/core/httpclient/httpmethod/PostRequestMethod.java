package hashtag.cms.core.httpclient.httpmethod;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.http.Header;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.client.methods.HttpUriRequest;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.StringEntity;

import java.net.URISyntaxException;
import java.util.List;
import java.util.Map;

public class PostRequestMethod implements HttpRequestMethod {

    @Override
    public HttpUriRequest createRequestObject(String url, List<Header> headers, Map<String, String> params, Object payload) throws URISyntaxException, JsonProcessingException {
        HttpPost post = new HttpPost(url);
        ObjectMapper mapper = new ObjectMapper();

        if (payload != null) {
            StringEntity entity = new StringEntity(mapper.writeValueAsString(payload),
                    ContentType.APPLICATION_JSON);
            post.setEntity(entity);
        }

        if (headers != null) {
            headers.forEach(post::addHeader);
        }
        return post;
    }

}
