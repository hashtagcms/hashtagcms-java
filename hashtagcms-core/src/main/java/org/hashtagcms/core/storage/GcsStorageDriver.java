package org.hashtagcms.core.storage;

import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpClient;
import java.time.Duration;

/**
 * Storage driver for Google Cloud Storage (GCS).
 * <p>
 * Connects to GCS using the Google Cloud Storage XML Interoperability API with GCS HMAC keys
 * via {@link AwsSigV4Signer} and standard {@link HttpClient}.
 */
@Slf4j
public class GcsStorageDriver implements StorageDriver {

    private final String bucket;
    private final String publicUrlBase;
    private final S3StorageDriver delegate;

    public GcsStorageDriver(StorageProperties properties) {
        this(properties.getGcs().getBucket(),
             properties.getGcs().getAccessKey(),
             properties.getGcs().getSecretKey(),
             properties.getGcs().getPublicUrlBase(),
             HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build());
    }

    public GcsStorageDriver(String bucket,
                            String accessKey,
                            String secretKey,
                            String publicUrlBase,
                            HttpClient httpClient) {
        this.bucket = (bucket != null) ? bucket.trim() : "";
        String defaultUrlBase = "https://storage.googleapis.com/" + this.bucket;
        this.publicUrlBase = (publicUrlBase != null && !publicUrlBase.isBlank())
                ? publicUrlBase.trim()
                : defaultUrlBase;

        // GCS S3-interoperability uses storage.googleapis.com endpoint with path-style access
        this.delegate = new S3StorageDriver(
                this.bucket,
                "auto",
                accessKey,
                secretKey,
                "https://storage.googleapis.com",
                true,
                this.publicUrlBase,
                httpClient
        );
    }

    @Override
    public String getDriverName() {
        return "gcs";
    }

    @Override
    public String store(InputStream inputStream, String path, String contentType, long size) throws IOException {
        log.debug("[storage:gcs] storing to GCS bucket '{}' at path '{}'", bucket, path);
        return delegate.store(inputStream, path, contentType, size);
    }

    @Override
    public boolean delete(String path) throws IOException {
        log.debug("[storage:gcs] deleting from GCS bucket '{}' at path '{}'", bucket, path);
        return delegate.delete(path);
    }

    @Override
    public boolean exists(String path) {
        return delegate.exists(path);
    }

    @Override
    public InputStream load(String path) throws IOException {
        return delegate.load(path);
    }

    @Override
    public String getUrl(String path) {
        if (path == null || path.isBlank()) return "";
        if (path.startsWith("http://") || path.startsWith("https://") || path.startsWith("//")) {
            return path;
        }
        String key = path.replace('\\', '/').trim();
        while (key.startsWith("/")) key = key.substring(1);
        String base = publicUrlBase.endsWith("/") ? publicUrlBase.substring(0, publicUrlBase.length() - 1) : publicUrlBase;
        return base + "/" + key;
    }
}
