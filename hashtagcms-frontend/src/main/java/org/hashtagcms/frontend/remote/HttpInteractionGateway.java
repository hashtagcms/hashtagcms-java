package org.hashtagcms.frontend.remote;

import lombok.extern.slf4j.Slf4j;
import org.hashtagcms.api.gateway.InteractionGateway;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

/**
 * {@link InteractionGateway} for a frontend in {@code api} mode: the contact form, newsletter and comments go to the
 * API's {@code /public/common/v1/*} endpoints, page views to {@code /public/kpi/v1/publish}.
 *
 * <p>Page views are sent in the background, so a slow API never delays the visitor; a view that cannot be sent is
 * logged and dropped. The visitor's IP is taken before the request ends, so the API's rate limit still counts the
 * visitor.</p>
 */
@Slf4j
public class HttpInteractionGateway implements InteractionGateway {

    private final ApiClient api;
    private final Executor background;

    public HttpInteractionGateway(ApiClient api, Executor background) {
        this.api = api;
        this.background = background;
    }

    @Override
    public void saveContact(String site, String name, String email, String phone, String comment) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("site", site);
        body.put("name", name);
        body.put("email", email);
        body.put("phone", phone);
        body.put("comment", comment);
        expectOk(api.post(ApiClient.CONTACT, body, null), "the contact form");
    }

    @Override
    public void subscribe(String site, String email) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("site", site);
        body.put("email", email);
        expectOk(api.post(ApiClient.NEWSLETTER, body, null), "the newsletter sign-up");
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> comments(String site, Long categoryId, Long pageId, boolean newestFirst) {
        boolean byCategory = categoryId != null && categoryId > 0;
        boolean byPage = pageId != null && pageId > 0;
        if (!byCategory && !byPage) return List.of();
        Map<String, Object> query = new LinkedHashMap<>();
        query.put("site", site);
        query.put("category_id", byCategory ? categoryId : null);
        query.put("page_id", byPage ? pageId : null);
        query.put("order", newestFirst ? "desc" : "asc");
        ApiClient.Response response = api.get(ApiClient.COMMENTS, query, null);
        expectOk(response, "the comments");
        Object rows = api.readTree(response);
        return rows instanceof List<?> list ? (List<Map<String, Object>>) list : List.of();
    }

    @Override
    public CommentResult saveComment(String site, CommentInput c, Long userId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("site", site);
        body.put("name", c.name());
        body.put("email", c.email());
        body.put("comment", c.comment());
        body.put("category_id", c.categoryId());
        body.put("page_id", c.pageId());
        body.put("parent_id", c.parentId());
        // Accepted by the API only with the internal key: this frontend signed the visitor in. The visitor's token,
        // when there is one, identifies them without the key.
        body.put("user_id", userId);
        ApiClient.Response response;
        try {
            response = api.post(ApiClient.COMMENT, body, org.hashtagcms.frontend.security.CurrentVisitor.apiToken());
        } catch (RuntimeException e) {
            log.error("Comment could not be sent to the API: {}", e.getMessage());
            // The visitor gets a plain answer; the error (which can name the API's host) stays in the log.
            return new CommentResult(null, "Your comment could not be posted. Please try again later.", 0);
        }
        Map<?, ?> answer = answer(response);
        Long siteId = number(answer.get("site_id"));
        Long count = number(answer.get("count"));
        if (response.ok() && Boolean.TRUE.equals(answer.get("success"))) {
            return new CommentResult(siteId, null, count == null ? 0 : count);
        }
        Object message = answer.get("message");
        String error = message != null ? String.valueOf(message) : "The API answered " + response.status();
        log.error("Comment could not be saved by the API: {}", error);
        return new CommentResult(siteId, error, count == null ? 0 : count);
    }

    @Override
    public void recordView(String type, long id) {
        String key = "category".equals(type) ? "categoryId" : "pageId";
        String visitorIp = ApiClient.currentVisitorIp();
        Runnable send = () -> {
            try {
                ApiClient.Response response = api.post(ApiClient.KPI_PUBLISH, Map.of(key, id), null, visitorIp);
                if (!response.ok()) {
                    log.warn("[frontend] the API answered {} for a {} view: {}", response.status(), type, response.body());
                }
            } catch (RuntimeException e) {
                log.warn("[frontend] {} view not sent to the API: {}", type, e.getMessage());
            }
        };
        try {
            background.execute(send);
        } catch (RejectedExecutionException e) {
            log.warn("[frontend] {} view dropped: {}", type, e.getMessage());
        }
    }

    private void expectOk(ApiClient.Response response, String what) {
        if (!response.ok()) {
            Object message = answer(response).get("message");
            throw new IllegalStateException("The API answered " + response.status() + " for " + what
                    + (message != null ? ": " + message : ""));
        }
    }

    private Map<?, ?> answer(ApiClient.Response response) {
        try {
            return api.readTree(response) instanceof Map<?, ?> map ? map : Map.of();
        } catch (RuntimeException e) {
            return Map.of();
        }
    }

    private static Long number(Object value) {
        if (value instanceof Number n) return n.longValue();
        if (value instanceof String s && !s.isBlank()) {
            try {
                return Long.valueOf(s.trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }
}
