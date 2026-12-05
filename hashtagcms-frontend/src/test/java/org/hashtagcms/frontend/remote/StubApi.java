package org.hashtagcms.frontend.remote;

import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** An {@link ApiClient} that answers from a table and records each call, for the gateway tests. */
class StubApi extends ApiClient {

    record Call(String method, String path, Map<String, Object> params, String bearer, String visitorIp) {
    }

    final List<Call> calls = new ArrayList<>();
    final Map<String, Response> answers = new LinkedHashMap<>();

    StubApi() {
        super(null, JsonMapper.builder().build(), "http://api.test/api", "secret");
    }

    StubApi answer(String path, int status, String body) {
        answers.put(path, new Response(status, body));
        return this;
    }

    @Override
    public Response get(String path, Map<String, ?> query, String bearerToken) {
        calls.add(new Call("GET", path, copy(query), bearerToken, null));
        return answers.getOrDefault(path, new Response(500, "{}"));
    }

    @Override
    public Response post(String path, Map<String, ?> body, String bearerToken, String visitorIp) {
        calls.add(new Call("POST", path, copy(body), bearerToken, visitorIp));
        return answers.getOrDefault(path, new Response(500, "{}"));
    }

    private static Map<String, Object> copy(Map<String, ?> m) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (m != null) out.putAll(m);
        return out;
    }

    Call last() {
        return calls.get(calls.size() - 1);
    }
}
