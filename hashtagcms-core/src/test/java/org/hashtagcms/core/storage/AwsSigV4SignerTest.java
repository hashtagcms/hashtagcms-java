package org.hashtagcms.core.storage;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AwsSigV4SignerTest {

    @Test
    void testSha256HexEmptyString() {
        String hash = AwsSigV4Signer.sha256Hex(new byte[0]);
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", hash);
    }

    @Test
    void testUriEncode() {
        assertEquals("test%20file.jpg", AwsSigV4Signer.uriEncode("test file.jpg", false));
        assertEquals("/path/to/my%20file.png", AwsSigV4Signer.uriEncode("/path/to/my file.png", true));
    }

    @Test
    void testSignGeneratesExpectedHeaders() {
        AwsSigV4Signer signer = new AwsSigV4Signer("AKIAIOSFODNN7EXAMPLE", "wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY", "us-east-1", "s3");
        Instant timestamp = Instant.parse("2026-09-19T12:00:00Z");

        Map<String, String> signed = signer.sign(
                "PUT",
                "/test-bucket/media/photo.jpg",
                Map.of(),
                Map.of("Host", "s3.us-east-1.amazonaws.com", "Content-Type", "image/jpeg"),
                "sample-image-bytes".getBytes(StandardCharsets.UTF_8),
                timestamp
        );

        assertNotNull(signed.get("Authorization"));
        assertTrue(signed.get("Authorization").startsWith("AWS4-HMAC-SHA256 Credential=AKIAIOSFODNN7EXAMPLE/20260919/us-east-1/s3/aws4_request"));
        assertTrue(signed.get("Authorization").contains("SignedHeaders="));
        assertTrue(signed.get("Authorization").contains("Signature="));
        assertEquals("20260919T120000Z", signed.get("x-amz-date"));
        assertEquals(AwsSigV4Signer.sha256Hex("sample-image-bytes".getBytes(StandardCharsets.UTF_8)), signed.get("x-amz-content-sha256"));
    }
}
