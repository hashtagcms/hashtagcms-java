package org.hashtagcms.core.storage;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Pure Java implementation of AWS Signature Version 4 (SigV4) for REST APIs.
 * <p>
 * Zero external dependencies. Compatible with Amazon S3, MinIO, Cloudflare R2,
 * DigitalOcean Spaces, Wasabi, and Google Cloud Storage (S3 XML interoperability).
 */
public class AwsSigV4Signer {

    private static final String HMAC_SHA256 = "HmacSHA256";
    private static final DateTimeFormatter AMZ_DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter DATE_STAMP_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);

    private final String accessKey;
    private final String secretKey;
    private final String region;
    private final String service;

    public AwsSigV4Signer(String accessKey, String secretKey, String region, String service) {
        this.accessKey = accessKey != null ? accessKey.trim() : "";
        this.secretKey = secretKey != null ? secretKey.trim() : "";
        this.region = (region != null && !region.isBlank()) ? region.trim() : "us-east-1";
        this.service = (service != null && !service.isBlank()) ? service.trim() : "s3";
    }

    /**
     * Sign an HTTP request and return the required headers (including Authorization, x-amz-date, and x-amz-content-sha256).
     *
     * @param method HTTP method ("GET", "PUT", "DELETE", "HEAD")
     * @param canonicalUri request path (e.g. "/bucket/file.jpg" or "/file.jpg")
     * @param queryParams query parameters (can be empty)
     * @param headers additional headers to include (e.g. Host, Content-Type)
     * @param payloadBytes payload body bytes (can be empty or null for GET/DELETE/HEAD)
     * @param timestamp the instant of the request
     * @return map of headers to attach to the HTTP request
     */
    public Map<String, String> sign(String method,
                                   String canonicalUri,
                                   Map<String, String> queryParams,
                                   Map<String, String> headers,
                                   byte[] payloadBytes,
                                   Instant timestamp) {
        String amzDate = AMZ_DATE_FORMAT.format(timestamp);
        String dateStamp = DATE_STAMP_FORMAT.format(timestamp);

        byte[] body = (payloadBytes != null) ? payloadBytes : new byte[0];
        String payloadHash = sha256Hex(body);

        Map<String, String> requestHeaders = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        if (headers != null) {
            requestHeaders.putAll(headers);
        }
        requestHeaders.put("x-amz-date", amzDate);
        requestHeaders.put("x-amz-content-sha256", payloadHash);

        // 1. Build Canonical Headers and Signed Headers
        Map<String, String> canonicalHeadersMap = new TreeMap<>();
        for (Map.Entry<String, String> entry : requestHeaders.entrySet()) {
            canonicalHeadersMap.put(entry.getKey().toLowerCase(Locale.ROOT), entry.getValue().trim());
        }

        StringBuilder canonicalHeaders = new StringBuilder();
        StringBuilder signedHeaders = new StringBuilder();
        for (Map.Entry<String, String> entry : canonicalHeadersMap.entrySet()) {
            canonicalHeaders.append(entry.getKey()).append(':').append(entry.getValue()).append('\n');
            if (signedHeaders.length() > 0) {
                signedHeaders.append(';');
            }
            signedHeaders.append(entry.getKey());
        }

        // 2. Build Canonical Query String
        StringBuilder canonicalQuery = new StringBuilder();
        if (queryParams != null && !queryParams.isEmpty()) {
            Map<String, String> sortedQuery = new TreeMap<>(queryParams);
            for (Map.Entry<String, String> entry : sortedQuery.entrySet()) {
                if (canonicalQuery.length() > 0) canonicalQuery.append('&');
                canonicalQuery.append(uriEncode(entry.getKey(), false))
                              .append('=')
                              .append(uriEncode(entry.getValue(), false));
            }
        }

        // 3. Build Canonical URI
        String cleanUri = (canonicalUri == null || canonicalUri.isBlank()) ? "/" : canonicalUri;
        String encodedUri = uriEncode(cleanUri, true);

        // 4. Canonical Request
        String canonicalRequest = method.toUpperCase(Locale.ROOT) + "\n" +
                encodedUri + "\n" +
                canonicalQuery + "\n" +
                canonicalHeaders + "\n" +
                signedHeaders + "\n" +
                payloadHash;

        // 5. String to Sign
        String credentialScope = dateStamp + "/" + region + "/" + service + "/aws4_request";
        String stringToSign = "AWS4-HMAC-SHA256\n" +
                amzDate + "\n" +
                credentialScope + "\n" +
                sha256Hex(canonicalRequest.getBytes(StandardCharsets.UTF_8));

        // 6. Derive Signing Key
        byte[] signingKey = getSignatureKey(secretKey, dateStamp, region, service);

        // 7. Calculate Signature
        byte[] signatureBytes = hmacSha256(stringToSign.getBytes(StandardCharsets.UTF_8), signingKey);
        String signature = toHex(signatureBytes);

        // 8. Build Authorization Header
        String authHeader = "AWS4-HMAC-SHA256 Credential=" + accessKey + "/" + credentialScope +
                ", SignedHeaders=" + signedHeaders +
                ", Signature=" + signature;

        Map<String, String> resultHeaders = new HashMap<>(requestHeaders);
        resultHeaders.put("Authorization", authHeader);
        return resultHeaders;
    }

    public static byte[] getSignatureKey(String key, String dateStamp, String regionName, String serviceName) {
        try {
            byte[] kSecret = ("AWS4" + key).getBytes(StandardCharsets.UTF_8);
            byte[] kDate = hmacSha256(dateStamp.getBytes(StandardCharsets.UTF_8), kSecret);
            byte[] kRegion = hmacSha256(regionName.getBytes(StandardCharsets.UTF_8), kDate);
            byte[] kService = hmacSha256(serviceName.getBytes(StandardCharsets.UTF_8), kRegion);
            return hmacSha256("aws4_request".getBytes(StandardCharsets.UTF_8), kService);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to calculate AWS SigV4 signing key", e);
        }
    }

    public static byte[] hmacSha256(byte[] data, byte[] key) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(new SecretKeySpec(key, HMAC_SHA256));
            return mac.doFinal(data);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to calculate HMAC-SHA256", e);
        }
    }

    public static String sha256Hex(byte[] data) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(data);
            return toHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", e);
        }
    }

    public static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    public static String uriEncode(CharSequence input, boolean path) {
        if (input == null) return "";
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < input.length(); i++) {
            char ch = input.charAt(i);
            if ((ch >= 'A' && ch <= 'Z') || (ch >= 'a' && ch <= 'z') ||
                (ch >= '0' && ch <= '9') || ch == '_' || ch == '-' || ch == '~' || ch == '.') {
                result.append(ch);
            } else if (ch == '/' && path) {
                result.append(ch);
            } else {
                result.append("%").append(String.format("%02X", (int) ch));
            }
        }
        return result.toString();
    }
}
