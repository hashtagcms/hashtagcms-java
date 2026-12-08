package org.hashtagcms.api.service;

import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.ObjectMapper;
import org.hashtagcms.api.constants.Constants;
import org.hashtagcms.api.dto.CategoryAllData;
import org.hashtagcms.api.dto.CategoryData;
import org.hashtagcms.support.exceptions.ErrorCode;
import org.hashtagcms.support.exceptions.ResourceNotFoundException;
import org.hashtagcms.core.repo.jparepos.CategoryRepository;
import io.micrometer.common.util.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Service class responsible for retrieving category-related data from CMS.
 */
@lombok.extern.slf4j.Slf4j
@Service
public class CategoryService {

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CategoryRepository categoryRepository;

    /**
     * Maps the rows of the native category queries to the DTOs. PostgreSQL folds the unquoted aliases of a native query to lower case
     * ({@code c.link_rewrite as linkRewrite} comes back as {@code linkrewrite}) while MySQL keeps their case, so the property names are matched ignoring case.
     */
    private volatile ObjectMapper rowMapper;

    private ObjectMapper rowMapper() {
        ObjectMapper m = rowMapper;
        if (m == null) {
            m = objectMapper.rebuild()
                    .enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_PROPERTIES)
                    // Native rows can carry NULL for primitive DTO fields (Jackson 3 fails on that by default).
                    .disable(tools.jackson.databind.DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
                    .build();
            rowMapper = m;
        }
        return m;
    }

    /**
     * Retrieves category information for the specified parameters.
     *
     * @param langId The language ID for the category
     * @param siteId The site ID for the category
     * @param queryParameters A map to store query parameters extracted from the URL
     * @param categoryUrl The URL path segment representing the category
     * @param platformId The platform ID for the category
     * @param isCacheDown Flag to bypass cache if true
     * @return The category data for the specified parameters
     * @throws ResourceNotFoundException if the category is not found or data conversion fails
     * @throws IllegalArgumentException if categoryUrl is blank or null
     */
    public CategoryData getCategoryInfo(final long langId, final long siteId,
                                      final Map<String, Object> queryParameters,
                                      final String categoryUrl, final long platformId,
                                      final boolean isCacheDown) {
        if (StringUtils.isBlank(categoryUrl)) {
            throw new ResourceNotFoundException(ErrorCode.RESOURCE_NOT_FOUND, "Category can not be blank or null.");
        }
        String linkRewrite;

        // ??
        if (categoryUrl.startsWith("/")) {
            linkRewrite = "/";
        } else {
            linkRewrite = categoryUrl.split("/")[0];
        }

        // A category whose own link rewrite has a slash ("v/event") is found by its whole path first; otherwise the first segment is the category and the rest is a sub page.
        Map<String, Object> found = null;
        boolean wholePath = false;
        if (!categoryUrl.startsWith("/") && categoryUrl.contains("/")) {
            found = isCacheDown
                    ? categoryRepository.findCategoryData(siteId, langId, categoryUrl, platformId)
                    : categoryRepository.findCategoryDataCached(siteId, langId, categoryUrl, platformId);
            wholePath = found != null && !found.isEmpty();
        }
        if (!wholePath) {
            found = isCacheDown
                    ? categoryRepository.findCategoryData(siteId, langId, linkRewrite, platformId)
                    : categoryRepository.findCategoryDataCached(siteId, langId, linkRewrite, platformId);
        }
        final Map<String, Object> map = found;

        CategoryData categoryData = null;

        if (map == null || map.isEmpty()) {
            throw new ResourceNotFoundException(ErrorCode.RESOURCE_NOT_FOUND,
                    "Category not found");
        }


        try {
            categoryData = rowMapper().convertValue(map, CategoryData.class);
        } catch (Exception ex) {
            throw new ResourceNotFoundException(ErrorCode.INVALID_DATA_CONVERION_MAPPING,
                    String.format("Not able to map the fetched data to CategoryData for link rewrite [%s], site Id [%s] and lang Id [%s]\"\n" +
                            "and platform Id : [%s] and exception is : %s",
                            categoryUrl, siteId, langId, platformId, ex.getMessage()));
        }

        // A dynamic category ("blog" with pattern "{link_rewrite?}"): the rest of the URL is its sub page.
        if (!wholePath && !StringUtils.isBlank(categoryData.getLinkRewritePattern())) {
            applyDynamicPattern(categoryData.getLinkRewritePattern(), categoryUrl, queryParameters);
        }
        return categoryData;
    }

    /**
     * PHP {@code RouteResolver::validateDynamicPattern}: more URL segments than the pattern has parameters is a 404
     * (a pattern with only optional parameters takes any number), and each segment after the
     * category goes to its own parameter. The category alone ("/blog") sets no parameter and is the category's
     * own page (the blog listing), so fewer segments than required parameters is not a 404, as in PHP.
     */
    static void applyDynamicPattern(String pattern, String categoryUrl, Map<String, Object> queryParameters) {
        int total = count(pattern, "}");
        int optional = count(pattern, "?}");
        int required = total - optional;
        int slash = categoryUrl.indexOf('/');
        String subPage = slash < 0 ? "" : categoryUrl.substring(slash + 1);
        int params = subPage.isEmpty() ? 0 : subPage.split("/").length;
        // PHP compares with the required count only, which also refused "{a}/{b?}" with both parts given.
        if (required != 0 && total < params) {
            throw new ResourceNotFoundException(ErrorCode.RESOURCE_NOT_FOUND, "Dynamic url is mismatched");
        }
        if (subPage.isEmpty() || queryParameters == null) {
            return;
        }
        // Each segment goes to its own parameter ({year}/{slug?} with 2026/my-post: year=2026, slug=my-post). Only
        // when there are more segments than parameters (a pattern of optional parameters takes any number) is the
        // rest kept together under the whole pattern's name, as before.
        String[] names = pattern.split("/");
        String[] segments = subPage.split("/");
        if (segments.length <= names.length) {
            for (int i = 0; i < segments.length; i++) {
                queryParameters.put(names[i].replace("{", "").replace("}", "").replace("?", ""), segments[i]);
            }
        } else {
            queryParameters.put(pattern.replace("{", "").replace("}", "").replace("?", ""), subPage);
        }
        queryParameters.put(Constants.SUBPAGE, subPage);
    }

    private static int count(String text, String part) {
        int n = 0;
        for (int i = text.indexOf(part); i >= 0; i = text.indexOf(part, i + part.length())) n++;
        return n;
    }

    /**
     * Retrieves all categories for the specified site, language, and platform.
     *
     * @param siteId The ID of the site
     * @param langId The language ID
     * @param platformId The platform ID
     * @param isCacheDown Flag to bypass cache if true
     * @return A list of all categories with their data
     * @throws ResourceNotFoundException if no categories are found for the given parameters
     */
    public List<CategoryAllData> getAllCategories(final long siteId,
                                                final long langId,
                                                final long platformId,
                                                final boolean isCacheDown) {

        List<Map<String, Object>> categoryInfo = isCacheDown
                ? categoryRepository.findCategoryAllDataBySiteIdLangIdAndPlatformId(siteId, langId, platformId)
                : categoryRepository.findCategoryAllDataBySiteIdLangIdAndPlatformIdCached(siteId, langId, platformId);

        if (categoryInfo.isEmpty()) {
            throw new ResourceNotFoundException(ErrorCode.RESOURCE_NOT_FOUND,
                    "Category not found");
        }

        List<CategoryAllData> categoryAllDataList = new ArrayList<>();

        categoryInfo.forEach(mp -> {
            try {
                categoryAllDataList.add(rowMapper().convertValue(mp, CategoryAllData.class));
            } catch (Exception ex) {
                log.warn("Object mapper conversion to java pojo failed in CategoryService", ex);
            }
        });


        return categoryAllDataList;
    }
}
