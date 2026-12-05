package org.hashtagcms.core.storage;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaTypeFactory;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * High-level media storage service for HashtagCMS.
 * <p>
 * Delegates to the active {@link StorageDriver} (local disk, AWS S3, MinIO, GCS).
 * Matches PHP HashtagCMS {@code UploadManager} path conventions:
 * {@code media/<module>/<year>/<month>/<unique_file>}.
 * <p>
 * Registered as a bean by {@link StorageAutoConfiguration} (not component-scanned),
 * so {@code htcms.storage.allowed-extensions} is always applied.
 */
@Slf4j
public class MediaStorageService {

    /**
     * File types accepted by default: images, audio/video, office documents, PDF, plain text
     * and archives. Deliberately excluded: anything a browser runs or renders as a page when
     * served from this origin (html, htm, xhtml, svg, xml, js, mjs, css), plus server-side
     * scripts and executables.
     */
    public static final Set<String> DEFAULT_ALLOWED_EXTENSIONS = Set.of(
            "jpg", "jpeg", "png", "gif", "webp", "avif", "bmp", "ico", "tif", "tiff",
            "mp4", "webm", "mov", "m4v", "ogv", "mp3", "wav", "ogg", "m4a", "aac", "flac",
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "odp", "rtf",
            "txt", "csv", "zip", "woff", "woff2", "ttf", "otf");

    private final StorageDriver storageDriver;
    private final Set<String> allowedExtensions;

    public MediaStorageService(StorageDriver storageDriver) {
        this(storageDriver, null);
    }

    /**
     * @param allowedExtensions comma-separated extensions to accept instead of
     *                          {@link #DEFAULT_ALLOWED_EXTENSIONS} ({@code htcms.storage.allowed-extensions});
     *                          blank keeps the default
     */
    public MediaStorageService(StorageDriver storageDriver, String allowedExtensions) {
        this.storageDriver = storageDriver;
        this.allowedExtensions = parseExtensions(allowedExtensions);
        log.info("[storage] MediaStorageService active driver: {}", storageDriver.getDriverName());
    }

    static Set<String> parseExtensions(String csv) {
        if (csv == null || csv.isBlank()) {
            return DEFAULT_ALLOWED_EXTENSIONS;
        }
        Set<String> out = new HashSet<>();
        for (String e : csv.split(",")) {
            String ext = e.trim().toLowerCase(Locale.ROOT);
            if (ext.startsWith(".")) ext = ext.substring(1);
            if (!ext.isEmpty()) out.add(ext);
        }
        return out.isEmpty() ? DEFAULT_ALLOWED_EXTENSIONS : Set.copyOf(out);
    }

    /**
     * Rejects file types outside the allowlist. Without this, a staff user could upload an
     * .html or .svg file whose script runs as whichever admin opens it, since media is served
     * from the CMS's own origin.
     *
     * @throws IllegalArgumentException when the extension is missing or not allowed
     */
    public void assertAllowed(String filename) {
        assertAllowed(filename, allowedExtensions);
    }

    /** {@link #assertAllowed(String)} against the given allowlist (e.g. {@link #DEFAULT_ALLOWED_EXTENSIONS}). */
    public static void assertAllowed(String filename, Set<String> allowedExtensions) {
        String name = filename == null ? "" : filename.trim();
        int dot = name.lastIndexOf('.');
        String ext = dot >= 0 ? name.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
        if (ext.isEmpty() || !allowedExtensions.contains(ext)) {
            throw new IllegalArgumentException("File type not allowed: " + (ext.isEmpty() ? "(none)" : "." + ext));
        }
    }

    /** Content type from the (allowlisted) extension, never the client's claim. */
    static String contentTypeFor(String filename) {
        return MediaTypeFactory.getMediaType(filename)
                .map(Object::toString)
                .orElse("application/octet-stream");
    }

    /**
     * Upload a single multipart file.
     *
     * @param module CMS module identifier (e.g. "gallery", "site", "festival", "theme")
     * @param file the uploaded file
     * @return stored path or public URL
     * @throws IOException on upload failure
     */
    public String upload(String module, MultipartFile file) throws IOException {
        return upload(module, file, true);
    }

    /**
     * Upload a single multipart file with optional month/year directory partition.
     *
     * @param module CMS module identifier
     * @param file the uploaded file
     * @param withMonthYear whether to organize into year/month subdirectories
     * @return stored path or public URL
     * @throws IOException on upload failure
     */
    public String upload(String module, MultipartFile file, boolean withMonthYear) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Cannot upload empty or null file");
        }
        String originalName = sanitizeFilename(file.getOriginalFilename());
        assertAllowed(originalName);
        String filename = System.currentTimeMillis() + "_" + originalName;
        String targetPath = getFolder(module, withMonthYear) + filename;
        String contentType = contentTypeFor(originalName);

        try (InputStream in = file.getInputStream()) {
            return storageDriver.store(in, targetPath, contentType, file.getSize());
        }
    }

    /**
     * Refuses data that is not a JSON object or array (checked by its first character, after any
     * byte-order mark and white space), so a file named {@code .json} cannot carry a page.
     *
     * @throws IllegalArgumentException when the data does not look like JSON
     */
    public static void assertJson(byte[] data) {
        int i = 0;
        if (data != null && data.length >= 3 && (data[0] & 0xFF) == 0xEF && (data[1] & 0xFF) == 0xBB && (data[2] & 0xFF) == 0xBF) i = 3;
        while (data != null && i < data.length && Character.isWhitespace(data[i])) i++;
        if (data == null || i >= data.length || (data[i] != '{' && data[i] != '[')) {
            throw new IllegalArgumentException("File type not allowed: the file is not JSON");
        }
    }

    /**
     * Stores JSON data as {@code <uuid>.json} in the module's month folder, as PHP does for Lottie files.
     *
     * @return stored path or public URL
     * @throws IllegalArgumentException when the data is not JSON
     * @throws IOException on upload failure
     */
    public String uploadJson(String module, byte[] data) throws IOException {
        assertJson(data);
        String targetPath = getFolder(module, true) + java.util.UUID.randomUUID() + ".json";
        try (InputStream in = new ByteArrayInputStream(data)) {
            return storageDriver.store(in, targetPath, "application/json", data.length);
        }
    }

    /**
     * Upload byte array data directly.
     *
     * @param module CMS module identifier
     * @param data file payload bytes
     * @param originalFilename original filename for extension and naming
     * @param contentType MIME type
     * @return stored path or public URL
     * @throws IOException on upload failure
     */
    public String upload(String module, byte[] data, String originalFilename, String contentType) throws IOException {
        if (data == null || data.length == 0) {
            throw new IllegalArgumentException("Cannot upload empty or null byte array");
        }
        String originalName = sanitizeFilename(originalFilename);
        assertAllowed(originalName);
        String filename = System.currentTimeMillis() + "_" + originalName;
        String targetPath = getFolder(module, true) + filename;

        try (InputStream in = new ByteArrayInputStream(data)) {
            return storageDriver.store(in, targetPath, contentTypeFor(originalName), data.length);
        }
    }

    /**
     * Upload multiple files in bulk.
     *
     * @param module CMS module identifier
     * @param files array of uploaded files
     * @return list of stored paths or public URLs
     * @throws IOException on upload failure
     */
    public List<String> uploadFiles(String module, MultipartFile[] files) throws IOException {
        if (files == null || files.length == 0) {
            return List.of();
        }
        List<String> results = new ArrayList<>(files.length);
        for (MultipartFile file : files) {
            if (file != null && !file.isEmpty()) {
                results.add(upload(module, file));
            }
        }
        return results;
    }

    /**
     * Delete a stored object.
     *
     * @param path the path or key returned by upload
     * @return true if deleted
     * @throws IOException on error
     */
    public boolean delete(String path) throws IOException {
        if (path == null || path.isBlank()) return false;
        return storageDriver.delete(path);
    }

    /**
     * Check if a stored object exists.
     *
     * @param path the path or key
     * @return true if exists
     */
    public boolean exists(String path) {
        if (path == null || path.isBlank()) return false;
        return storageDriver.exists(path);
    }

    /**
     * Load an input stream for a stored object.
     *
     * @param path the path or key
     * @return open InputStream
     * @throws IOException on error
     */
    public InputStream load(String path) throws IOException {
        return storageDriver.load(path);
    }

    /**
     * Resolve the public or web-accessible URL for the given key/path.
     *
     * @param path stored key/path
     * @return public accessible URL
     */
    public String getUrl(String path) {
        return storageDriver.getUrl(path);
    }

    /**
     * Generate standard storage directory path matching PHP {@code UploadManager::getFolder}.
     *
     * @param module module name
     * @param withMonthYear whether to append /year/month
     * @return folder path ending with /
     */
    public String getFolder(String module, boolean withMonthYear) {
        String mod = (module != null && !module.isBlank()) ? module.trim().toLowerCase() : "media";
        String folder = "media/" + mod;
        if (withMonthYear) {
            LocalDate now = LocalDate.now();
            String year = String.valueOf(now.getYear());
            String month = now.getMonth().name().toLowerCase();
            folder = folder + "/" + year + "/" + month;
        }
        return folder + "/";
    }

    /**
     * Sanitize a filename to prevent path traversal and shell injection.
     */
    public static String sanitizeFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            return UUID.randomUUID().toString();
        }
        // Extract base name if path was sent
        String name = filename.replace('\\', '/');
        int lastSlash = name.lastIndexOf('/');
        if (lastSlash >= 0) {
            name = name.substring(lastSlash + 1);
        }
        // Keep only safe characters: letters, numbers, dot, dash, underscore
        String safe = name.replaceAll("[^a-zA-Z0-9._-]", "_")
                          .replaceAll("_+", "_")
                          .replaceAll("_+\\.", ".");
        if (safe.isBlank() || safe.equals(".") || safe.equals("..")) {
            return UUID.randomUUID().toString();
        }
        return safe;
    }

    public StorageDriver getStorageDriver() {
        return storageDriver;
    }
}
