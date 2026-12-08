package org.hashtagcms.admin.controller;

import org.hashtagcms.core.model.Category;
import org.junit.jupiter.api.Test;

import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The Page and Blog forms offer only the site's dynamic categories, like PHP parentOnlyDynamic (QA audit v5). */
class ContentCategoriesTest {

    private static Category cat(long id, long siteId, String pattern, boolean deleted) {
        Category c = new Category();
        c.setId(id);
        c.setSiteId(siteId);
        c.setLinkRewritePattern(pattern);
        if (deleted) c.setDeletedAt(new Date());
        return c;
    }

    @Test
    void onlyThisSitesCategoriesWithAPattern() {
        List<Category> all = List.of(
                cat(1, 1, null, false),
                cat(2, 1, "{link_rewrite?}", false),
                cat(3, 1, "", false),
                cat(9, 1, "{link_rewrite}", false),
                cat(10, 2, "{link_rewrite}", false),
                cat(11, 1, "{link_rewrite}", true));
        assertThat(PageSaveSupport.dynamicCategories(all, 1L)).extracting(Category::getId).containsExactly(2L, 9L);
    }
}
