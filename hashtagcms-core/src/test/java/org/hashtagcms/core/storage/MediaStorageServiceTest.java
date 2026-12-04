package org.hashtagcms.core.storage;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MediaStorageServiceTest {

    private StorageDriver storageDriver;
    private MediaStorageService mediaStorageService;

    @BeforeEach
    void setUp() {
        storageDriver = Mockito.mock(StorageDriver.class);
        when(storageDriver.getDriverName()).thenReturn("mock");
        mediaStorageService = new MediaStorageService(storageDriver);
    }

    @Test
    void testGetFolderFormatting() {
        LocalDate now = LocalDate.now();
        String expectedSuffix = now.getYear() + "/" + now.getMonth().name().toLowerCase() + "/";

        assertEquals("media/gallery/" + expectedSuffix, mediaStorageService.getFolder("gallery", true));
        assertEquals("media/gallery/", mediaStorageService.getFolder("gallery", false));
        assertEquals("media/site/" + expectedSuffix, mediaStorageService.getFolder("SITE", true));
        assertEquals("media/media/" + expectedSuffix, mediaStorageService.getFolder(null, true));
    }

    @Test
    void testSanitizeFilename() {
        assertEquals("photo.jpg", MediaStorageService.sanitizeFilename("photo.jpg"));
        assertEquals("photo.jpg", MediaStorageService.sanitizeFilename("/path/to/photo.jpg"));
        assertEquals("photo.jpg", MediaStorageService.sanitizeFilename("C:\\path\\to\\photo.jpg"));
        assertEquals("my_special_image.png", MediaStorageService.sanitizeFilename("my special@image!.png"));
        assertNotNull(MediaStorageService.sanitizeFilename("../"));
        assertFalse(MediaStorageService.sanitizeFilename("..").contains(".."));
    }

    @Test
    void testUploadMultipartFile() throws IOException {
        MockMultipartFile file = new MockMultipartFile(
                "image", "avatar.png", "image/png", "fake-image".getBytes(StandardCharsets.UTF_8));

        when(storageDriver.store(any(InputStream.class), anyString(), eq("image/png"), eq(10L)))
                .thenAnswer(inv -> inv.getArgument(1));

        String resultPath = mediaStorageService.upload("user", file);

        assertNotNull(resultPath);
        assertTrue(resultPath.startsWith("media/user/"));
        assertTrue(resultPath.endsWith("_avatar.png"));
        verify(storageDriver, times(1)).store(any(), anyString(), eq("image/png"), eq(10L));
    }

    @Test
    void testUploadByteArray() throws IOException {
        byte[] data = "banner-bytes".getBytes(StandardCharsets.UTF_8);

        when(storageDriver.store(any(InputStream.class), anyString(), eq("image/jpeg"), eq((long) data.length)))
                .thenAnswer(inv -> inv.getArgument(1));

        String resultPath = mediaStorageService.upload("banners", data, "hero.jpg", "image/jpeg");

        assertNotNull(resultPath);
        assertTrue(resultPath.startsWith("media/banners/"));
        assertTrue(resultPath.endsWith("_hero.jpg"));
    }

    @Test
    void testUploadFilesBulk() throws IOException {
        MockMultipartFile file1 = new MockMultipartFile("files", "img1.png", "image/png", new byte[]{1, 2});
        MockMultipartFile file2 = new MockMultipartFile("files", "img2.png", "image/png", new byte[]{3, 4});

        when(storageDriver.store(any(), anyString(), anyString(), anyLong()))
                .thenAnswer(inv -> inv.getArgument(1));

        List<String> paths = mediaStorageService.uploadFiles("gallery", new MockMultipartFile[]{file1, file2});

        assertEquals(2, paths.size());
        assertTrue(paths.get(0).endsWith("_img1.png"));
        assertTrue(paths.get(1).endsWith("_img2.png"));
    }

    @Test
    void testDelegatedOperations() throws IOException {
        when(storageDriver.delete("path/to/file")).thenReturn(true);
        when(storageDriver.exists("path/to/file")).thenReturn(true);
        when(storageDriver.load("path/to/file")).thenReturn(new ByteArrayInputStream(new byte[]{1}));
        when(storageDriver.getUrl("path/to/file")).thenReturn("/uploads/path/to/file");

        assertTrue(mediaStorageService.delete("path/to/file"));
        assertTrue(mediaStorageService.exists("path/to/file"));
        assertNotNull(mediaStorageService.load("path/to/file"));
        assertEquals("/uploads/path/to/file", mediaStorageService.getUrl("path/to/file"));
    }

    @Test
    void rejectsFileTypesThatRunInTheBrowser() throws IOException {
        for (String name : new String[]{"x.html", "x.HTM", "x.svg", "x.js", "x.xhtml", "x.jsp", "noext", "x.png.html"}) {
            MockMultipartFile f = new MockMultipartFile("image", name, "image/png", new byte[]{1});
            assertThrows(IllegalArgumentException.class, () -> mediaStorageService.upload("gallery", f), name);
        }
        verify(storageDriver, never()).store(any(), anyString(), any(), anyLong());
    }

    @Test
    void storesContentTypeFromTheExtensionNotTheClient() throws IOException {
        MockMultipartFile f = new MockMultipartFile("image", "pic.png", "text/html", new byte[]{1, 2});
        when(storageDriver.store(any(), anyString(), anyString(), anyLong())).thenAnswer(inv -> inv.getArgument(1));

        mediaStorageService.upload("gallery", f);

        verify(storageDriver).store(any(), anyString(), eq("image/png"), eq(2L));
    }

    @Test
    void allowlistIsConfigurable() {
        MediaStorageService custom = new MediaStorageService(storageDriver, " .PNG, gpx ");
        assertDoesNotThrow(() -> custom.assertAllowed("track.gpx"));
        assertThrows(IllegalArgumentException.class, () -> custom.assertAllowed("doc.pdf"));
    }
}
