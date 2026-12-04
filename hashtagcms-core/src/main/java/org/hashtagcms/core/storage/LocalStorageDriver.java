package org.hashtagcms.core.storage;

import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;

/**
 * Local filesystem implementation of {@link StorageDriver}.
 * <p>
 * Stores files in a local directory (e.g. {@code uploads/}) and generates web URLs
 * relative to the configured base URL (e.g. {@code /uploads/media/gallery/...}).
 * Includes strict path-traversal prevention.
 */
@Slf4j
public class LocalStorageDriver implements StorageDriver {

    private final Path rootLocation;
    private final String baseUrl;

    public LocalStorageDriver(StorageProperties properties) {
        String dir = properties.getLocal().getUploadDir();
        if (dir == null || dir.isBlank()) {
            dir = "uploads";
        }
        this.rootLocation = Paths.get(dir).toAbsolutePath().normalize();

        String url = properties.getLocal().getBaseUrl();
        if (url == null || url.isBlank()) {
            url = "/uploads";
        }
        if (!url.startsWith("/")) {
            url = "/" + url;
        }
        if (url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }
        this.baseUrl = url;

        initDirectory();
    }

    public LocalStorageDriver(Path rootLocation, String baseUrl) {
        this.rootLocation = rootLocation.toAbsolutePath().normalize();
        String url = (baseUrl != null && !baseUrl.isBlank()) ? baseUrl : "/uploads";
        if (!url.startsWith("/")) url = "/" + url;
        if (url.endsWith("/")) url = url.substring(0, url.length() - 1);
        this.baseUrl = url;
        initDirectory();
    }

    private void initDirectory() {
        try {
            if (!Files.exists(rootLocation)) {
                Files.createDirectories(rootLocation);
                log.info("[storage] initialized local upload directory at: {}", rootLocation);
            }
        } catch (IOException e) {
            log.error("[storage] failed to initialize upload directory {}: {}", rootLocation, e.getMessage(), e);
        }
    }

    @Override
    public String getDriverName() {
        return "local";
    }

    @Override
    public String store(InputStream inputStream, String path, String contentType, long size) throws IOException {
        Path destination = resolveSafePath(path);
        Path parent = destination.getParent();
        if (parent != null && !Files.exists(parent)) {
            Files.createDirectories(parent);
        }
        Files.copy(inputStream, destination, StandardCopyOption.REPLACE_EXISTING);
        log.debug("[storage:local] stored {} ({} bytes)", destination, size);
        return normalizeKey(path);
    }

    @Override
    public boolean delete(String path) throws IOException {
        Path target = resolveSafePath(path);
        boolean deleted = Files.deleteIfExists(target);
        log.debug("[storage:local] delete {} -> {}", target, deleted);
        return deleted;
    }

    @Override
    public boolean exists(String path) {
        try {
            Path target = resolveSafePath(path);
            return Files.exists(target);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    @Override
    public InputStream load(String path) throws IOException {
        Path target = resolveSafePath(path);
        if (!Files.exists(target)) {
            throw new IOException("File not found in local storage: " + path);
        }
        return Files.newInputStream(target);
    }

    @Override
    public String getUrl(String path) {
        if (path == null || path.isBlank()) {
            return "";
        }
        if (path.startsWith("http://") || path.startsWith("https://") || path.startsWith("//")) {
            return path;
        }
        String clean = normalizeKey(path);
        return baseUrl + "/" + clean;
    }

    public Path getRootLocation() {
        return rootLocation;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    private Path resolveSafePath(String rawPath) {
        if (rawPath == null || rawPath.isBlank()) {
            throw new IllegalArgumentException("Storage path must not be empty");
        }
        String clean = normalizeKey(rawPath);
        Path resolved = rootLocation.resolve(clean).normalize();
        if (!resolved.startsWith(rootLocation)) {
            throw new IllegalArgumentException("Path traversal attempt detected: " + rawPath);
        }
        return resolved;
    }

    private String normalizeKey(String path) {
        String p = path.replace('\\', '/').trim();
        while (p.startsWith("/")) {
            p = p.substring(1);
        }
        return p;
    }
}
