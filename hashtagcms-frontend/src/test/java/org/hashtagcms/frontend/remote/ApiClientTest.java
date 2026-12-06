package org.hashtagcms.frontend.remote;

import com.sun.net.httpserver.HttpServer;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What goes over the wire: the key, the visitor's IP (only with the key), the token and a JSON body. */
class ApiClientTest {

    private HttpServer server;
    private CloseableHttpClient http;
    private final Map<String, String> seen = new ConcurrentHashMap<>();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/hashtagcms", exchange -> {
            seen.clear();
            seen.put("method", exchange.getRequestMethod());
            seen.put("uri", exchange.getRequestURI().toString());
            exchange.getRequestHeaders().forEach((k, v) -> seen.put(k.toLowerCase(), v.get(0)));
            seen.put("body", new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] out = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(exchange.getRequestURI().getPath().endsWith("/missing") ? 404 : 200, out.length);
            exchange.getResponseBody().write(out);
            exchange.close();
        });
        server.start();
        http = HttpClients.createDefault();
    }

    @AfterEach
    void stop() throws IOException {
        http.close();
        server.stop(0);
    }

    private ApiClient client(String key) {
        return new ApiClient(http, JsonMapper.builder().build(),
                "http://127.0.0.1:" + server.getAddress().getPort() + "/api/hashtagcms", key);
    }

    @Test
    void getSendsTheQueryKeyAndToken() {
        ApiClient.Response r = client("secret").get("/public/sites/v1/load-data",
                Map.of("site", "htcms", "category", "a b"), "tok");
        assertThat(r.ok()).isTrue();
        assertThat(seen.get("uri")).startsWith("/api/hashtagcms/public/sites/v1/load-data?").contains("site=htcms").contains("category=a+b");
        assertThat(seen.get("x-htcms-internal-key")).isEqualTo("secret");
        assertThat(seen.get("authorization")).isEqualTo("Bearer tok");
        assertThat(seen.get("accept")).isEqualTo("application/json");
    }

    @Test
    void postSendsJsonAndTheVisitorsIpOnlyWithTheKey() {
        client("secret").post("/public/common/v1/contact", Map.of("name", "Ann"), null, "203.0.113.9");
        assertThat(seen.get("method")).isEqualTo("POST");
        assertThat(seen.get("content-type")).startsWith("application/json");
        assertThat(seen.get("body")).isEqualTo("{\"name\":\"Ann\"}");
        assertThat(seen.get("x-forwarded-for")).isEqualTo("203.0.113.9");

        client("").post("/public/common/v1/contact", Map.of("name", "Ann"), null, "203.0.113.9");
        assertThat(seen).doesNotContainKeys("x-forwarded-for", "x-htcms-internal-key", "authorization");
    }

    @Test
    void anErrorStatusIsReturnedAndAnUnreachableApiIsThrown() {
        assertThat(client("").get("/missing", null, null).status()).isEqualTo(404);
        ApiClient down = new ApiClient(http, JsonMapper.builder().build(), "http://127.0.0.1:1/api", "");
        assertThatThrownBy(() -> down.get("/x", null, null)).isInstanceOf(ApiClient.ApiUnavailableException.class);
    }
}
