package org.hashtagcms.core.storage;

import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpRequest;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/** The JDK HTTP client refuses Host and Content-Length from callers; S3 uploads failed with "restricted header name". */
class S3RequestHeadersTest {

    @Test
    void signedHeadersTheClientSetsItselfAreLeftOut() {
        Map<String, String> signed = new LinkedHashMap<>();
        signed.put("Host", "localhost:9000");
        signed.put("Content-Length", "3");
        signed.put("Content-Type", "image/png");
        signed.put("x-amz-date", "20261205T000000Z");
        signed.put("Authorization", "AWS4-HMAC-SHA256 Credential=x");
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:9000/b/k"))
                .PUT(HttpRequest.BodyPublishers.ofByteArray(new byte[3]));

        assertThatCode(() -> S3StorageDriver.applyHeaders(builder, signed)).doesNotThrowAnyException();
        HttpRequest request = builder.build();

        assertThat(request.headers().map()).containsKeys("Content-Type", "x-amz-date", "Authorization")
                .doesNotContainKeys("Host", "Content-Length");
    }
}
