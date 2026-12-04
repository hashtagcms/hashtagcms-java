package org.hashtagcms.core.storage;

import java.io.IOException;
import java.io.InputStream;

/**
 * Pluggable Storage Driver SPI for HashtagCMS.
 * <p>
 * Implementations include local filesystem ({@link LocalStorageDriver}),
 * Amazon S3 / MinIO / S3-compatible ({@link S3StorageDriver}), and Google Cloud Storage ({@link GcsStorageDriver}).
 */
public interface StorageDriver {

    /**
     * Unique identifier for this storage driver (e.g. "local", "s3", "minio", "gcs").
     */
    String getDriverName();

    /**
     * Store an input stream at the designated path/key.
     *
     * @param inputStream data stream to upload
     * @param path target relative key/path (e.g. "media/gallery/2026/september/photo.jpg")
     * @param contentType MIME type of the file (e.g. "image/jpeg")
     * @param size total size in bytes (-1 if unknown)
     * @return stored path or public URL identifier
     * @throws IOException on I/O error
     */
    String store(InputStream inputStream, String path, String contentType, long size) throws IOException;

    /**
     * Delete an object by key/path.
     *
     * @param path target relative key/path
     * @return {@code true} if deleted or non-existent; {@code false} on error
     * @throws IOException on I/O error
     */
    boolean delete(String path) throws IOException;

    /**
     * Check whether an object exists.
     *
     * @param path target relative key/path
     * @return {@code true} if the object exists
     */
    boolean exists(String path);

    /**
     * Read an object's input stream.
     *
     * @param path target relative key/path
     * @return open InputStream (caller must close)
     * @throws IOException on I/O error or if not found
     */
    InputStream load(String path) throws IOException;

    /**
     * Resolve the public or web-accessible URL for the given key/path.
     *
     * @param path target relative key/path
     * @return web-accessible URL (absolute or context-relative)
     */
    String getUrl(String path);
}
