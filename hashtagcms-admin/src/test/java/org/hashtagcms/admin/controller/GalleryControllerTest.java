package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.baseoperations.AddEditOperations;
import org.hashtagcms.admin.cmsmodel.GalleryWrapper;
import org.hashtagcms.admin.service.ViewRenderer;
import org.hashtagcms.admin.util.HashtagCmsValidator;
import org.hashtagcms.core.model.Gallery;
import org.hashtagcms.core.repo.jparepos.GalleryRepository;
import org.hashtagcms.core.storage.MediaStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GalleryControllerTest {

    @Mock private GalleryWrapper galleryWrapper;
    @Mock private GalleryRepository galleryRepository;
    @Mock private HashtagCmsValidator validator;
    @Mock private JdbcTemplate jdbcTemplate;
    @Mock private ViewRenderer viewRenderer;
    @Mock private MediaStorageService mediaStorageService;
    @Mock private AddEditOperations<Gallery, Long> addEditOperations;

    private GalleryController galleryController;

    @BeforeEach
    void setUp() {
        galleryController = new GalleryController(galleryWrapper);
        ReflectionTestUtils.setField(galleryController, "galleryRepository", galleryRepository);
        ReflectionTestUtils.setField(galleryController, "validator", validator);
        ReflectionTestUtils.setField(galleryController, "jdbcTemplate", jdbcTemplate);
        ReflectionTestUtils.setField(galleryController, "viewRenderer", viewRenderer);
        ReflectionTestUtils.setField(galleryController, "mediaStorageService", mediaStorageService);
        ReflectionTestUtils.setField(galleryController, "addEditOperations", addEditOperations);
    }

    @Test
    void testUploadFilesEmpty() {
        ResponseEntity<?> response = galleryController.uploadFiles(new MultipartFile[0], "banners", "image", "tag1");
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void testUploadFilesSuccess() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "images[]", "banner.png", "image/png", new byte[]{1, 2, 3});

        when(viewRenderer.getActiveAdminSiteId()).thenReturn(1L);
        when(mediaStorageService.upload(eq("gallery"), any(MultipartFile.class))).thenReturn("media/gallery/2026/09/banner.png");

        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), eq(1L), anyString())).thenReturn(101L);
        when(jdbcTemplate.queryForList(anyString(), any(Object[].class))).thenReturn(List.of(
                Map.of("id", 101L, "path", "gallery/2026/09/banner.png")
        ));

        ResponseEntity<?> response = galleryController.uploadFiles(
                new MultipartFile[]{file}, "banners", "image", "banner,home");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);

        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("status")).isEqualTo(true);
        assertThat(body.get("message")).isEqualTo("Images uploaded successfully");

        verify(mediaStorageService).upload(eq("gallery"), any(MultipartFile.class));
    }

    @Test
    void testStoreAddSuccessWithFiles() throws Exception {
        MockMultipartFile file1 = new MockMultipartFile("image", "pic1.jpg", "image/jpeg", new byte[]{1, 2});
        MockMultipartFile file2 = new MockMultipartFile("image", "pic2.jpg", "image/jpeg", new byte[]{3, 4});

        org.springframework.mock.web.MockMultipartHttpServletRequest request =
                new org.springframework.mock.web.MockMultipartHttpServletRequest();
        request.addFile(file1);
        request.addFile(file2);

        Map<String, Object> params = new java.util.HashMap<>();
        params.put("site_id", "1");
        params.put("media_type", "image");
        params.put("group_name", "banners");
        params.put("tags", "tagA,tagB");

        var valResult = new HashtagCmsValidator.ValidationResult(Map.of());
        when(validator.validate(anyMap(), anyMap())).thenReturn(valResult);

        when(mediaStorageService.upload(eq("gallery"), any(MultipartFile.class))).thenReturn("media/gallery/pic.jpg");

        when(galleryRepository.save(any(Gallery.class))).thenAnswer(invocation -> {
            Gallery g = invocation.getArgument(0);
            g.setId(201L);
            return g;
        });
        when(viewRenderer.view(anyString())).thenReturn("common/saveinfo");
        when(viewRenderer.render(anyString(), anyMap(), any())).thenReturn("common/saveinfo");

        org.springframework.ui.ExtendedModelMap model = new org.springframework.ui.ExtendedModelMap();
        String result = galleryController.store(request, params, null, model);

        assertThat(result).isEqualTo("common/saveinfo");
        verify(galleryRepository, times(2)).save(any(Gallery.class));
        verify(jdbcTemplate, atLeastOnce()).update(startsWith("DELETE FROM gallery_tag"), eq(201L));
    }

    @Test
    void testStoreAddMissingFiles() {
        org.springframework.mock.web.MockHttpServletRequest request =
                new org.springframework.mock.web.MockHttpServletRequest();

        Map<String, Object> params = new java.util.HashMap<>();
        params.put("site_id", "1");
        params.put("media_type", "image");

        var valResult = new HashtagCmsValidator.ValidationResult(Map.of());
        when(validator.validate(anyMap(), anyMap())).thenReturn(valResult);
        when(viewRenderer.view(anyString())).thenReturn("common/saveinfo");
        when(viewRenderer.render(anyString(), anyMap(), any())).thenReturn("common/saveinfo");

        org.springframework.ui.ExtendedModelMap model = new org.springframework.ui.ExtendedModelMap();
        String result = galleryController.store(request, params, null, model);

        assertThat(result).isEqualTo("common/saveinfo");
        verify(galleryRepository, never()).save(any(Gallery.class));
    }

    @Test
    void testStoreEditSuccess() throws Exception {
        org.springframework.mock.web.MockHttpServletRequest request =
                new org.springframework.mock.web.MockHttpServletRequest();

        Map<String, Object> params = new java.util.HashMap<>();
        params.put("id", "50");
        params.put("site_id", "1");
        params.put("media_type", "image");
        params.put("group_name", "icons");
        params.put("tags", "icon,ui");

        var valResult = new HashtagCmsValidator.ValidationResult(Map.of());
        when(validator.validate(anyMap(), anyMap())).thenReturn(valResult);

        Gallery existing = Gallery.builder()
                .id(50L)
                .siteId(1L)
                .path("gallery/old.png")
                .mediaType("image")
                .build();
        when(galleryRepository.findById(50L)).thenReturn(java.util.Optional.of(existing));
        when(galleryRepository.save(any(Gallery.class))).thenReturn(existing);
        when(viewRenderer.view(anyString())).thenReturn("common/saveinfo");
        when(viewRenderer.render(anyString(), anyMap(), any())).thenReturn("common/saveinfo");

        org.springframework.ui.ExtendedModelMap model = new org.springframework.ui.ExtendedModelMap();
        String result = galleryController.store(request, params, null, model);

        assertThat(result).isEqualTo("common/saveinfo");
        verify(galleryRepository).save(existing);
        assertThat(existing.getGroupName()).isEqualTo("icons");
    }

    @Test
    @SuppressWarnings("unchecked")
    void updateIndexAcceptsTopLevelArrayAndClearsSiteConfigCache() {
        org.hashtagcms.core.cache.SiteConfigCacheEvictor evictor = mock(org.hashtagcms.core.cache.SiteConfigCacheEvictor.class);
        ReflectionTestUtils.setField(galleryController, "siteConfigCacheEvictor", evictor);
        when(viewRenderer.getActiveAdminSiteId()).thenReturn(3L);
        // only rows of the admin's current site (audit v7)
        when(jdbcTemplate.update(eq("UPDATE galleries SET position = ? WHERE id = ? AND site_id = ?"), anyInt(), anyLong(), eq(3L))).thenReturn(1);

        ResponseEntity<?> r = galleryController.updateIndex(List.of(
                Map.of("id", 5, "position", 1),
                Map.of("where", Map.of("id", 6), "position", 2)));

        verify(jdbcTemplate).update("UPDATE galleries SET position = ? WHERE id = ? AND site_id = ?", 1, 5L, 3L);
        verify(jdbcTemplate).update("UPDATE galleries SET position = ? WHERE id = ? AND site_id = ?", 2, 6L, 3L);
        verify(evictor).clearConfigCache(3L);
        assertThat((Map<Object, Object>) r.getBody()).containsEntry("isSaved", true).containsEntry("indexUpdated", 2);
    }

    @Test
    @SuppressWarnings("unchecked")
    void updateIndexRejectsNonListPayload() {
        ResponseEntity<?> r = galleryController.updateIndex(Map.of("data", "nope"));
        assertThat((Map<Object, Object>) r.getBody()).containsEntry("error", "Invalid data format");
        verifyNoInteractions(jdbcTemplate);
    }
}
