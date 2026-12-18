package org.hashtagcms.admin.controller;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

/** Page and blog media (hero image and attachment) are saved like PHP BlogPageCommon::saveBlogPageData. */
class PageMediaTest {

    private static final PageSaveSupport.Picker PICK = (source, keys) -> {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String k : keys) if (source.containsKey(k)) out.put(k, source.get(k));
        return out;
    };

    private static final Function<MultipartFile, String> UPLOAD =
            f -> (f == null || f.isEmpty()) ? null : "page/2026/december/" + f.getOriginalFilename();

    private static Map<String, Object> media(Map<String, Object> request, MultipartFile img, MultipartFile attachment) {
        Map<String, Object> page = new HashMap<>();
        PageSaveSupport.putMedia(page, PICK, request, UPLOAD, img, attachment);
        return page;
    }

    private static MockMultipartFile file(String name, String filename) {
        return new MockMultipartFile(name, filename, "application/octet-stream", new byte[] {1});
    }

    @Test
    void uploadedFilesAreStored() {
        Map<String, Object> page = media(Map.of(), file("img", "hero.png"), file("attachment", "guide.pdf"));
        assertThat(page).containsEntry("img", "page/2026/december/hero.png")
                .containsEntry("attachment", "page/2026/december/guide.pdf");
    }

    @Test
    void nothingPostedLeavesTheColumnsAlone() {
        Map<String, Object> page = media(Map.of("img_deleted", "0", "attachment_deleted", "0", "image_path", ""),
                new MockMultipartFile("img", new byte[0]), null);
        assertThat(page).doesNotContainKeys("img", "attachment");
    }

    @Test
    void removeEmptiesTheColumn() {
        Map<String, Object> page = media(Map.of("img_deleted", "1", "attachment_deleted", "1"), null, null);
        assertThat(page).containsEntry("img", "").containsEntry("attachment", "");
    }

    @Test
    void imagePathSetsTheImageAndAnUploadWins() {
        assertThat(media(Map.of("image_path", "/assets/hero.jpg", "img_deleted", "1"), null, null))
                .containsEntry("img", "/assets/hero.jpg");
        assertThat(media(Map.of("image_path", "/assets/hero.jpg"), file("img", "new.png"), null))
                .containsEntry("img", "page/2026/december/new.png");
    }
}
