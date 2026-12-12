package org.hashtagcms.frontend.remote;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.apache.http.HttpEntity;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.client.methods.HttpRequestBase;
import org.apache.http.client.utils.URIBuilder;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.util.EntityUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * HTTP calls from a frontend in {@code api} mode to the HashtagCMS API. Every call sends:
 *
 * <ul>
 *   <li>{@code Accept: application/json};</li>
 *   <li>the internal key ({@code htcms.api.internal-key}) as {@value #INTERNAL_KEY_HEADER}, when one is set;</li>
 *   <li>with the key, the visitor's IP as {@code X-Forwarded-For}, so the API's rate limits count visitors and not
 *       this server (the API believes that header only from a caller with the key);</li>
 *   <li>the visitor's API token as {@code Authorization: Bearer ...}, for the calls made for a signed-in
 *       visitor.</li>
 * </ul>
 *
 * <p>Paths are the PHP API's ({@code /public/sites/v1/load-data} and so on), the same paths the Java API serves, so
 * this frontend works with either.</p>
 */
@Slf4j
public class ApiClient {

    public static final String INTERNAL_KEY_HEADER = "X-Htcms-Internal-Key";
    public static final String FORWARDED_FOR = "X-Forwarded-For";

    // The PHP API's paths; base URL includes the API prefix.
    public static final String SITE_CONFIGS = "/public/configs/v1/site-configs";
    public static final String LOAD_DATA = "/public/sites/v1/load-data";
    public static final String SITEMAP = "/public/sites/v1/sitemap";
    public static final String BLOG_LATESTS = "/public/sites/v1/blog/latests";
    public static final String BLOG_STORY = "/public/sites/v1/blog/story";
    public static final String CONTACT = "/public/common/v1/contact";
    public static final String NEWSLETTER = "/public/common/v1/newsletter";
    public static final String COMMENTS = "/public/common/v1/comments";
    public static final String COMMENT = "/public/common/v1/comment";
    public static final String KPI_PUBLISH = "/public/kpi/v1/publish";
    public static final String REGISTER = "/public/user/v1/register";
    public static final String LOGIN = "/public/user/v1/login";
    public static final String LOGOUT = "/user/v1/logout";
    public static final String PASSWORD_FORGOT = "/public/user/v1/password/forgot";
    public static final String PASSWORD_RESET = "/public/user/v1/password/reset";
    public static final String ME = "/user/v1/me";
    public static final String PROFILE = "/user/v1/profile";

    /** An answer from the API. */
    public record Response(int status, String body) {
        public boolean ok() {
            return status >= 200 && status < 300;
        }
    }

    /** The API could not be reached, or its answer could not be read. */
    public static class ApiUnavailableException extends RuntimeException {
        public ApiUnavailableException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    private final CloseableHttpClient http;
    private final ObjectMapper mapper;
    private final String baseUrl;
    private final String internalKey;

    /**
     * @param baseUrl     the API's base URL including its prefix, with no trailing slash
     * @param internalKey {@code htcms.api.internal-key}, or blank
     */
    public ApiClient(CloseableHttpClient http, ObjectMapper mapper, String baseUrl, String internalKey) {
        this.http = http;
        // Lenient reading: an API (PHP's in particular) may leave a field out, send null for a number, send an empty
        // object as [] (an empty PHP array), or send a number as a string.
        this.mapper = mapper.rebuild()
                .disable(tools.jackson.databind.DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
                .disable(tools.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .enable(tools.jackson.databind.DeserializationFeature.ACCEPT_EMPTY_ARRAY_AS_NULL_OBJECT)
                .build();
        this.baseUrl = baseUrl;
        this.internalKey = internalKey == null ? "" : internalKey.trim();
    }

    public ObjectMapper mapper() {
        return mapper;
    }

    public String baseUrl() {
        return baseUrl;
    }

    public boolean hasInternalKey() {
        return !internalKey.isEmpty();
    }

    /** GET {@code path} with {@code query} (null values are left out). */
    public Response get(String path, Map<String, ?> query, String bearerToken) {
        return send("GET", path, query, null, bearerToken, currentVisitorIp());
    }

    /** POST {@code body} to {@code path} as JSON. */
    public Response post(String path, Map<String, ?> body, String bearerToken) {
        return post(path, body, bearerToken, currentVisitorIp());
    }

    /** POST with a visitor IP captured earlier, for calls made after the visitor's request has ended. */
    public Response post(String path, Map<String, ?> body, String bearerToken, String visitorIp) {
        return send("POST", path, null, body, bearerToken, visitorIp);
    }

    /** Reads the body as {@code type}. */
    public <T> T read(Response response, Class<T> type) {
        try {
            return mapper.readValue(response.body(), type);
        } catch (RuntimeException e) {
            throw new ApiUnavailableException("The API's answer could not be read: " + e.getMessage(), e);
        }
    }

    /** Reads the body as JSON into maps, lists and plain values. */
    public Object readTree(Response response) {
        return read(response, Object.class);
    }

    /** The IP of the visitor whose request is being handled on this thread, or null. */
    public static String currentVisitorIp() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            HttpServletRequest request = attrs.getRequest();
            return request.getRemoteAddr();
        }
        return null;
    }

    private Response send(String method, String path, Map<String, ?> query, Map<String, ?> body,
                          String bearerToken, String visitorIp) {
        String url = baseUrl + path;
        HttpRequestBase request;
        try {
            URIBuilder uri = new URIBuilder(url, StandardCharsets.UTF_8);
            if (query != null) {
                query.forEach((k, v) -> {
                    if (v != null) uri.addParameter(k, String.valueOf(v));
                });
            }
            if ("POST".equals(method)) {
                HttpPost post = new HttpPost(uri.build());
                post.setEntity(new StringEntity(mapper.writeValueAsString(body == null ? Map.of() : body),
                        ContentType.APPLICATION_JSON));
                request = post;
            } else {
                request = new HttpGet(uri.build());
            }
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("Bad API URL " + url + ": " + e.getMessage(), e);
        }
        request.setHeader("Accept", "application/json");
        if (!internalKey.isEmpty()) {
            request.setHeader(INTERNAL_KEY_HEADER, internalKey);
            if (visitorIp != null && !visitorIp.isBlank()) {
                request.setHeader(FORWARDED_FOR, visitorIp);
            }
        }
        if (bearerToken != null && !bearerToken.isBlank()) {
            request.setHeader("Authorization", "Bearer " + bearerToken);
        }
        try (CloseableHttpResponse response = http.execute(request)) {
            HttpEntity entity = response.getEntity();
            String text = entity == null ? "" : EntityUtils.toString(entity, StandardCharsets.UTF_8);
            int status = response.getStatusLine().getStatusCode();
            log.debug("[frontend] {} {} -> {}", method, path, status);
            return new Response(status, text);
        } catch (IOException e) {
            throw new ApiUnavailableException("The API at " + baseUrl + " could not be reached (" + method + " " + path
                    + "): " + e.getMessage(), e);
        }
    }
}
