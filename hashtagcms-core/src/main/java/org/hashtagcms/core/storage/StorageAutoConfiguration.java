package org.hashtagcms.core.storage;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Spring Auto-Configuration for HashtagCMS Media and File Storage.
 * <p>
 * Activates the appropriate {@link StorageDriver} (local, s3, minio, gcs) based on
 * {@code htcms.storage.driver} and exposes {@link MediaStorageService}.
 */
@Slf4j
@Configuration
@EnableConfigurationProperties(StorageProperties.class)
public class StorageAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(StorageDriver.class)
    @ConditionalOnProperty(name = "htcms.storage.driver", havingValue = "local", matchIfMissing = true)
    public StorageDriver localStorageDriver(StorageProperties properties) {
        log.info("[storage] registering LocalStorageDriver (dir: {}, baseUrl: {})",
                properties.getLocal().getUploadDir(), properties.getLocal().getBaseUrl());
        return new LocalStorageDriver(properties);
    }

    @Bean
    @ConditionalOnMissingBean(StorageDriver.class)
    @ConditionalOnProperty(name = "htcms.storage.driver", havingValue = "s3")
    public StorageDriver s3StorageDriver(StorageProperties properties) {
        log.info("[storage] registering S3StorageDriver for bucket '{}' (region: {})",
                properties.getS3().getBucket(), properties.getS3().getRegion());
        return new S3StorageDriver(properties);
    }

    @Bean
    @ConditionalOnMissingBean(StorageDriver.class)
    @ConditionalOnProperty(name = "htcms.storage.driver", havingValue = "minio")
    public StorageDriver minioStorageDriver(StorageProperties properties) {
        log.info("[storage] registering MinIO S3StorageDriver for endpoint '{}' (bucket: {})",
                properties.getS3().getEndpoint(), properties.getS3().getBucket());
        // MinIO requires path-style access
        properties.getS3().setPathStyleAccess(true);
        return new S3StorageDriver(properties);
    }

    @Bean
    @ConditionalOnMissingBean(StorageDriver.class)
    @ConditionalOnProperty(name = "htcms.storage.driver", havingValue = "gcs")
    public StorageDriver gcsStorageDriver(StorageProperties properties) {
        log.info("[storage] registering GcsStorageDriver for bucket '{}'", properties.getGcs().getBucket());
        return new GcsStorageDriver(properties);
    }

    @Bean
    @ConditionalOnMissingBean(MediaStorageService.class)
    public MediaStorageService mediaStorageService(StorageDriver storageDriver,
            @org.springframework.beans.factory.annotation.Value("${htcms.storage.allowed-extensions:}") String allowedExtensions) {
        return new MediaStorageService(storageDriver, allowedExtensions);
    }
}
