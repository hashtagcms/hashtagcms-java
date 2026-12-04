package org.hashtagcms.core.storage;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for HashtagCMS media and file storage.
 * <p>
 * Controls the active storage driver ({@code local}, {@code s3}, {@code minio}, {@code gcs})
 * and provider-specific credentials, endpoints, and buckets.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "htcms.storage")
public class StorageProperties {

    /**
     * Active storage driver: {@code local}, {@code s3}, {@code minio}, {@code gcs}.
     * Defaults to {@code local}.
     */
    private String driver = "local";

    /** Configuration for the local filesystem driver. */
    private Local local = new Local();

    /** Configuration for Amazon S3 and MinIO / S3-compatible backends. */
    private S3 s3 = new S3();

    /** Configuration for Google Cloud Storage (GCS). */
    private Gcs gcs = new Gcs();

    @Getter
    @Setter
    public static class Local {
        /** Local filesystem directory for uploaded files. Defaults to {@code uploads}. */
        private String uploadDir = "uploads";

        /** Public web URL prefix mapped to the upload directory. Defaults to {@code /uploads}. */
        private String baseUrl = "/uploads";
    }

    @Getter
    @Setter
    public static class S3 {
        /** S3 Bucket name. */
        private String bucket = "";

        /** AWS Region (e.g. {@code us-east-1}, {@code ap-south-1}). */
        private String region = "us-east-1";

        /** AWS Access Key ID. */
        private String accessKey = "";

        /** AWS Secret Access Key. */
        private String secretKey = "";

        /**
         * Optional custom endpoint URL (required for MinIO e.g. {@code http://localhost:9000},
         * Cloudflare R2, or DigitalOcean Spaces).
         */
        private String endpoint = "";

        /**
         * Whether to use path-style access ({@code endpoint/bucket/key}) instead of virtual-hosted-style
         * ({@code bucket.endpoint/key}). Standard AWS S3 uses false; MinIO typically requires true.
         */
        private boolean pathStyleAccess = false;

        /**
         * Optional public URL base (e.g. {@code https://cdn.example.com} or CloudFront distribution).
         * If omitted, standard S3 or endpoint URLs are constructed.
         */
        private String publicUrlBase = "";
    }

    @Getter
    @Setter
    public static class Gcs {
        /** GCS Bucket name. */
        private String bucket = "";

        /** Google Cloud Project ID. */
        private String projectId = "";

        /** GCS HMAC Access Key (for S3-compatible XML API interoperability). */
        private String accessKey = "";

        /** GCS HMAC Secret Key. */
        private String secretKey = "";

        /** Optional path to Google Cloud service account JSON file. */
        private String credentialsPath = "";

        /**
         * Optional public URL base. If omitted, defaults to
         * {@code https://storage.googleapis.com/{bucket}}.
         */
        private String publicUrlBase = "";
    }
}
