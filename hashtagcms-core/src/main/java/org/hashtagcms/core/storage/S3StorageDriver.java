package org.hashtagcms.core.storage;

import lombok.extern.slf4j.Slf4j;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * Storage driver for Amazon S3, MinIO, Cloudflare R2, and S3-compatible object stores.
 * <p>
 * Built on Java's standard {@link HttpClient} and {@link AwsSigV4Signer} with zero external
 * SDK dependencies. Supports both virtual-hosted-style and path-style requests.
 */
@Slf4j
public class S3StorageDriver implements StorageDriver {

    private final String bucket;
    private final String region;
    private final String endpoint;
    private final boolean pathStyleAccess;
    private final String publicUrlBase;
    private final AwsSigV4Signer signer;
    private final HttpClient httpClient;

    public S3StorageDriver(StorageProperties properties) {
        this(properties.getS3().getBucket(),
             properties.getS3().getRegion(),
             properties.getS3().getAccessKey(),
             properties.getS3().getSecretKey(),
             properties.getS3().getEndpoint(),
             properties.getS3().isPathStyleAccess(),
             properties.getS3().getPublicUrlBase(),
             HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build());
    }

    public S3StorageDriver(String bucket,
                           String region,
                           String accessKey,
                           String secretKey,
                           String endpoint,
                           boolean pathStyleAccess,
                           String publicUrlBase,
                           HttpClient httpClient) {
        this.bucket = (bucket != null) ? bucket.trim() : "";
        this.region = (region != null && !region.isBlank()) ? region.trim() : "us-east-1";
        this.endpoint = (endpoint != null) ? endpoint.trim() : "";
        this.pathStyleAccess = pathStyleAccess;
        this.publicUrlBase = (publicUrlBase != null) ? publicUrlBase.trim() : "";
        this.signer = new AwsSigV4Signer(accessKey, secretKey, this.region, "s3");
        this.httpClient = (httpClient != null) ? httpClient
                : HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
    }

    @Override
    public String getDriverName() {
        return "s3";
    }

    @Override
    public String store(InputStream inputStream, String path, String contentType, long size) throws IOException {
        String key = normalizeKey(path);
        byte[] data = inputStream.readAllBytes();
        String mime = (contentType != null && !contentType.isBlank()) ? contentType : "application/octet-stream";

        RequestTarget target = resolveTarget(key);
        Map<String, String> headers = new HashMap<>();
        headers.put("Host", target.host);
        headers.put("Content-Type", mime);
        headers.put("Content-Length", String.valueOf(data.length));

        Map<String, String> signedHeaders = signer.sign(
                "PUT", target.canonicalUri, Map.of(), headers, data, Instant.now());

        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(target.fullUri)
                .PUT(HttpRequest.BodyPublishers.ofByteArray(data));

        applyHeaders(builder, signedHeaders);

        try {
            HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            if (status >= 200 && status < 300) {
                log.debug("[storage:s3] uploaded key '{}' to bucket '{}' (HTTP {})", key, bucket, status);
                return key;
            } else {
                throw new IOException("S3 PUT failed with status " + status + ": " + response.body());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("S3 PUT interrupted", e);
        }
    }

    @Override
    public boolean delete(String path) throws IOException {
        String key = normalizeKey(path);
        RequestTarget target = resolveTarget(key);
        Map<String, String> headers = Map.of("Host", target.host);

        Map<String, String> signedHeaders = signer.sign(
                "DELETE", target.canonicalUri, Map.of(), headers, new byte[0], Instant.now());

        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(target.fullUri)
                .DELETE();

        applyHeaders(builder, signedHeaders);

        try {
            HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            log.debug("[storage:s3] delete key '{}' -> HTTP {}", key, status);
            return status >= 200 && status < 300;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("S3 DELETE interrupted", e);
        }
    }

    @Override
    public boolean exists(String path) {
        String key = normalizeKey(path);
        RequestTarget target = resolveTarget(key);
        Map<String, String> headers = Map.of("Host", target.host);

        Map<String, String> signedHeaders = signer.sign(
                "HEAD", target.canonicalUri, Map.of(), headers, new byte[0], Instant.now());

        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(target.fullUri)
                .method("HEAD", HttpRequest.BodyPublishers.noBody());

        applyHeaders(builder, signedHeaders);

        try {
            HttpResponse<Void> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.discarding());
            return response.statusCode() == 200;
        } catch (Exception e) {
            log.warn("[storage:s3] exists check failed for '{}': {}", key, e.getMessage());
            return false;
        }
    }

    @Override
    public InputStream load(String path) throws IOException {
        String key = normalizeKey(path);
        RequestTarget target = resolveTarget(key);
        Map<String, String> headers = Map.of("Host", target.host);

        Map<String, String> signedHeaders = signer.sign(
                "GET", target.canonicalUri, Map.of(), headers, new byte[0], Instant.now());

        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(target.fullUri)
                .GET();

        applyHeaders(builder, signedHeaders);

        try {
            HttpResponse<InputStream> response = httpClient.send(
                    builder.build(), HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() == 200) {
                return response.body();
            } else {
                throw new IOException("S3 GET failed with status " + response.statusCode());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("S3 GET interrupted", e);
        }
    }

    @Override
    public String getUrl(String path) {
        if (path == null || path.isBlank()) return "";
        if (path.startsWith("http://") || path.startsWith("https://") || path.startsWith("//")) {
            return path;
        }
        String key = normalizeKey(path);
        if (publicUrlBase != null && !publicUrlBase.isBlank()) {
            String base = publicUrlBase.endsWith("/") ? publicUrlBase.substring(0, publicUrlBase.length() - 1) : publicUrlBase;
            return base + "/" + key;
        }
        RequestTarget target = resolveTarget(key);
        return target.fullUri.toString();
    }

    /** Headers java.net.http sets itself and refuses from callers ("restricted header name"). They are still signed. */
    private static final java.util.Set<String> RESTRICTED = java.util.Set.of("host", "content-length", "connection", "expect", "upgrade");

    /** Adds the signed headers to the request, leaving out the ones the HTTP client sets itself (with the same values). */
    static void applyHeaders(HttpRequest.Builder builder, Map<String, String> signedHeaders) {
        signedHeaders.forEach((name, value) -> {
            if (!RESTRICTED.contains(name.toLowerCase(java.util.Locale.ROOT))) {
                builder.header(name, value);
            }
        });
    }

    private RequestTarget resolveTarget(String key) {
        String cleanKey = normalizeKey(key);
        if (!endpoint.isBlank()) {
            URI endpointUri = URI.create(endpoint);
            String host = endpointUri.getAuthority();
            if (pathStyleAccess) {
                String canonicalUri = "/" + bucket + "/" + cleanKey;
                URI fullUri = URI.create(endpoint + canonicalUri);
                return new RequestTarget(host, canonicalUri, fullUri);
            } else {
                String hostPrefix = bucket + "." + endpointUri.getHost();
                int port = endpointUri.getPort();
                String hostHeader = (port != -1 && port != 80 && port != 443) ? hostPrefix + ":" + port : hostPrefix;
                String scheme = endpointUri.getScheme();
                String canonicalUri = "/" + cleanKey;
                URI fullUri = URI.create(scheme + "://" + hostHeader + canonicalUri);
                return new RequestTarget(hostHeader, canonicalUri, fullUri);
            }
        } else {
            // Standard AWS S3
            if (pathStyleAccess) {
                String host = "s3." + region + ".amazonaws.com";
                String canonicalUri = "/" + bucket + "/" + cleanKey;
                URI fullUri = URI.create("https://" + host + canonicalUri);
                return new RequestTarget(host, canonicalUri, fullUri);
            } else {
                String host = bucket + ".s3." + region + ".amazonaws.com";
                String canonicalUri = "/" + cleanKey;
                URI fullUri = URI.create("https://" + host + canonicalUri);
                return new RequestTarget(host, canonicalUri, fullUri);
            }
        }
    }

    private String normalizeKey(String path) {
        String p = path.replace('\\', '/').trim();
        while (p.startsWith("/")) {
            p = p.substring(1);
        }
        return p;
    }

    private static class RequestTarget {
        final String host;
        final String canonicalUri;
        final URI fullUri;

        RequestTarget(String host, String canonicalUri, URI fullUri) {
            this.host = host;
            this.canonicalUri = canonicalUri;
            this.fullUri = fullUri;
        }
    }
}
