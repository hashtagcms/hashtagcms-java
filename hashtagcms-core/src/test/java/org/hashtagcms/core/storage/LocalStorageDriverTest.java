package org.hashtagcms.core.storage;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class LocalStorageDriverTest {

    @TempDir
    Path tempDir;

    private LocalStorageDriver driver;

    @BeforeEach
    void setUp() {
        driver = new LocalStorageDriver(tempDir, "/uploads");
    }

    @Test
    void testStoreAndLoad() throws IOException {
        String content = "Hello HashtagCMS Media Storage";
        InputStream in = new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8));
        String path = "media/gallery/2026/09/test.txt";

        String storedKey = driver.store(in, path, "text/plain", content.length());
        assertEquals("media/gallery/2026/09/test.txt", storedKey);

        Path physicalFile = tempDir.resolve("media/gallery/2026/09/test.txt");
        assertTrue(Files.exists(physicalFile));

        try (InputStream loaded = driver.load(path)) {
            String readContent = new String(loaded.readAllBytes(), StandardCharsets.UTF_8);
            assertEquals(content, readContent);
        }
    }

    @Test
    void testExistsAndDelete() throws IOException {
        String path = "media/delete-me.txt";
        InputStream in = new ByteArrayInputStream("to delete".getBytes(StandardCharsets.UTF_8));
        driver.store(in, path, "text/plain", 9);

        assertTrue(driver.exists(path));
        assertFalse(driver.exists("media/non-existent.txt"));

        boolean deleted = driver.delete(path);
        assertTrue(deleted);
        assertFalse(driver.exists(path));
    }

    @Test
    void testGetUrl() {
        assertEquals("/uploads/media/gallery/photo.jpg", driver.getUrl("media/gallery/photo.jpg"));
        assertEquals("/uploads/media/gallery/photo.jpg", driver.getUrl("/media/gallery/photo.jpg"));
        assertEquals("https://cdn.example.com/photo.jpg", driver.getUrl("https://cdn.example.com/photo.jpg"));
        assertEquals("", driver.getUrl(null));
    }

    @Test
    void testPathTraversalPrevented() {
        InputStream in = new ByteArrayInputStream("hack".getBytes(StandardCharsets.UTF_8));
        assertThrows(IllegalArgumentException.class, () -> driver.store(in, "../../etc/passwd", "text/plain", 4));
        assertThrows(IllegalArgumentException.class, () -> driver.load("../outside.txt"));
        assertThrows(IllegalArgumentException.class, () -> driver.delete("../outside.txt"));
    }
}
