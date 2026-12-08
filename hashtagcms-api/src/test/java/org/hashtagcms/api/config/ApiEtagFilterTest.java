package org.hashtagcms.api.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/** ETag / 304 on API answers, as PHP's Etag middleware, even with Spring Security's Cache-Control: no-store. */
class ApiEtagFilterTest {

    private final ApiEtagFilter filter = new ApiEtagFilter();

    private static FilterChain answer(int status, String body) {
        return (req, res) -> {
            HttpServletResponse response = (HttpServletResponse) res;
            response.setHeader("Cache-Control", "no-cache, no-store, max-age=0, must-revalidate");
            response.setStatus(status);
            response.setContentType("application/json");
            response.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
        };
    }

    private MockHttpServletResponse run(String method, String ifNoneMatch, int status, String body) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, "/api/hashtagcms/public/sites/v1/load-data");
        if (ifNoneMatch != null) request.addHeader("If-None-Match", ifNoneMatch);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, answer(status, body));
        return response;
    }

    @Test
    void getGetsAnEtagAndAMatchingIfNoneMatchGets304WithNoBody() throws Exception {
        MockHttpServletResponse first = run("GET", null, 200, "{\"site\":1}");
        String etag = first.getHeader("ETag");
        assertThat(etag).isNotBlank();
        assertThat(first.getContentAsString()).isEqualTo("{\"site\":1}");

        MockHttpServletResponse again = run("GET", etag, 200, "{\"site\":1}");
        assertThat(again.getStatus()).isEqualTo(304);
        assertThat(again.getContentAsByteArray()).isEmpty();
        assertThat(again.getHeader("ETag")).isEqualTo(etag);

        MockHttpServletResponse changed = run("GET", etag, 200, "{\"site\":2}");
        assertThat(changed.getStatus()).isEqualTo(200);
        assertThat(changed.getHeader("ETag")).isNotEqualTo(etag);
        assertThat(changed.getContentAsString()).isEqualTo("{\"site\":2}");
    }

    @Test
    void postsAndErrorsAreLeftAlone() throws Exception {
        assertThat(run("POST", null, 200, "{}").getHeader("ETag")).isNull();
        MockHttpServletResponse notFound = run("GET", null, 404, "{\"error\":1}");
        assertThat(notFound.getHeader("ETag")).isNull();
        assertThat(notFound.getContentAsString()).isEqualTo("{\"error\":1}");
    }
}
