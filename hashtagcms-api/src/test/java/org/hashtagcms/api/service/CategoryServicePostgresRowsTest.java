package org.hashtagcms.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import tools.jackson.databind.ObjectMapper;
import org.hashtagcms.api.dto.CategoryAllData;
import org.hashtagcms.api.dto.CategoryData;
import org.hashtagcms.core.repo.jparepos.CategoryRepository;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * PostgreSQL folds the unquoted aliases of a native query to lower case ({@code c.link_rewrite as linkRewrite} comes back as {@code linkrewrite}), MySQL keeps them.
 * The category rows must map to the DTOs either way. These rows are what PostgreSQL returns.
 */
class CategoryServicePostgresRowsTest {

    private CategoryService service(CategoryRepository repo) {
        CategoryService s = new CategoryService();
        ReflectionTestUtils.setField(s, "objectMapper", new ObjectMapper());
        ReflectionTestUtils.setField(s, "categoryRepository", repo);
        return s;
    }

    @Test
    void aSingleCategoryRowWithLowerCaseAliasesMapsToTheDto() {
        Map<String, Object> row = new HashMap<>();
        row.put("id", 1L);
        row.put("linkrewrite", "/");
        row.put("publishstatus", 1);
        row.put("siteid", 1L);
        row.put("themeid", 2L);
        row.put("metatitle", "Home");
        row.put("name", "Home");
        CategoryRepository repo = mock(CategoryRepository.class);
        when(repo.findCategoryData(anyLong(), anyLong(), anyString(), anyLong())).thenReturn(row);

        CategoryData data = service(repo).getCategoryInfo(1, 1, new HashMap<>(), "/", 1, true);

        assertEquals("/", data.getLinkRewrite());
        assertEquals(2L, data.getThemeId());
        assertEquals("Home", data.getMetaTitle());
    }

    @Test
    void theListOfCategoriesMapsTheSameWay() {
        Map<String, Object> row = new HashMap<>();
        row.put("id", 3L);
        row.put("linkrewrite", "login");
        row.put("langid", 1L);
        row.put("name", "Login");
        CategoryRepository repo = mock(CategoryRepository.class);
        when(repo.findCategoryAllDataBySiteIdLangIdAndPlatformId(anyLong(), anyLong(), anyLong())).thenReturn(List.of(row));

        List<CategoryAllData> all = service(repo).getAllCategories(1, 1, 1, true);

        assertEquals(1, all.size());
        assertEquals("login", all.get(0).getLinkRewrite());
    }

    @Test
    void aCategoryWhoseLinkRewriteHasASlashIsFoundByItsWholePathBeforeTheFirstSegment() {
        Map<String, Object> deep = new HashMap<>();
        deep.put("id", 12L);
        deep.put("linkrewrite", "v/event");
        deep.put("name", "Event");
        Map<String, Object> shallow = new HashMap<>();
        shallow.put("id", 11L);
        shallow.put("linkrewrite", "v");
        shallow.put("name", "V");
        CategoryRepository repo = mock(CategoryRepository.class);
        when(repo.findCategoryData(anyLong(), anyLong(), org.mockito.ArgumentMatchers.eq("v/event"), anyLong())).thenReturn(deep);
        when(repo.findCategoryData(anyLong(), anyLong(), org.mockito.ArgumentMatchers.eq("v"), anyLong())).thenReturn(shallow);
        when(repo.findCategoryData(anyLong(), anyLong(), org.mockito.ArgumentMatchers.eq("blog"), anyLong())).thenReturn(Map.of("id", 2L, "linkrewrite", "blog", "name", "Blog"));

        assertEquals("v/event", service(repo).getCategoryInfo(1, 1, new HashMap<>(), "v/event", 1, true).getLinkRewrite());
        assertEquals("v", service(repo).getCategoryInfo(1, 1, new HashMap<>(), "v/some-host", 1, true).getLinkRewrite());
        assertEquals("blog", service(repo).getCategoryInfo(1, 1, new HashMap<>(), "blog/2026/01/post", 1, true).getLinkRewrite());
    }
}
