package org.hashtagcms.api.service;

import org.hashtagcms.api.constants.Constants;
import org.hashtagcms.support.exceptions.ResourceNotFoundException;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** PHP RouteResolver::validateDynamicPattern for dynamic categories (QA audit v5). */
class CategoryDynamicPatternTest {

    @Test
    void theCategoryAloneSetsNoSubPage() {
        Map<String, Object> params = new HashMap<>();
        CategoryService.applyDynamicPattern("{link_rewrite?}", "blog", params);
        assertThat(params).doesNotContainKeys("link_rewrite", Constants.SUBPAGE);
    }

    @Test
    void theRestOfTheUrlIsTheSubPage() {
        Map<String, Object> params = new HashMap<>();
        CategoryService.applyDynamicPattern("{link_rewrite?}", "blog/my-post", params);
        assertThat(params).containsEntry("link_rewrite", "my-post").containsEntry(Constants.SUBPAGE, "my-post");
    }

    @Test
    void moreSegmentsThanRequiredParametersIsNotFound() {
        assertThatThrownBy(() -> CategoryService.applyDynamicPattern("{link_rewrite}", "support/a/b", new HashMap<>()))
                .isInstanceOf(ResourceNotFoundException.class);
        Map<String, Object> ok = new HashMap<>();
        CategoryService.applyDynamicPattern("{link_rewrite}", "support/a", ok);
        assertThat(ok).containsEntry("link_rewrite", "a");
    }

    @Test
    void mixedPatternsTakeUpToAllTheirParameters() {
        Map<String, Object> params = new HashMap<>();
        CategoryService.applyDynamicPattern("{year}/{slug?}", "news/2026/my-post", params);
        // each segment to its own parameter (audit v7)
        assertThat(params).containsEntry("year", "2026").containsEntry("slug", "my-post")
                .containsEntry(Constants.SUBPAGE, "2026/my-post").doesNotContainKey("year/slug");
        Map<String, Object> yearOnly = new HashMap<>();
        CategoryService.applyDynamicPattern("{year}/{slug?}", "news/2026", yearOnly);
        assertThat(yearOnly).containsEntry("year", "2026").doesNotContainKey("slug");
        assertThatThrownBy(() -> CategoryService.applyDynamicPattern("{year}/{slug?}", "news/2026/a/b", new HashMap<>()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void optionalOnlyPatternsTakeAnyNumberOfSegments() {
        Map<String, Object> params = new HashMap<>();
        CategoryService.applyDynamicPattern("{link_rewrite?}", "blog/2026/01/post", params);
        assertThat(params).containsEntry("link_rewrite", "2026/01/post");
    }
}
