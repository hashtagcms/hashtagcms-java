package org.hashtagcms.api.service;

import org.hashtagcms.api.dto.CategoryData;
import org.hashtagcms.api.dto.LoadDataRequest;
import org.hashtagcms.api.mappers.LangDataMapper;
import org.hashtagcms.api.mappers.PlatformDataMapper;
import org.hashtagcms.api.mappers.SiteDataMapper;
import org.hashtagcms.api.menuloaders.MenuLoader;
import org.hashtagcms.support.exceptions.ResourceNotFoundException;
import org.hashtagcms.core.model.Lang;
import org.hashtagcms.core.model.Platform;
import org.hashtagcms.core.model.Site;
import org.apache.http.Header;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link LoadDataService}'s theme resolution: a category renders
 * from its own theme when assigned, otherwise falls back to the site's default
 * theme, and errors clearly when neither is set.
 */
@ExtendWith(MockitoExtension.class)
class LoadDataServiceThemeTest {

    @Mock private LangService langService;
    @Mock private PlatformService platformService;
    @Mock private SiteInfoService siteInfoService;
    @Mock private CategoryService categoryService;
    @Mock private SiteDataMapper siteDataMapper;
    @Mock private LangDataMapper langDataMapper;
    @Mock private PlatformDataMapper platformDataMapper;
    @Mock private ThemeInfoService themeInfoService;
    @Mock private MenuLoader menuLoader;

    @InjectMocks private LoadDataService service;

    /** Marker used to short-circuit loadData right at the getThemeInfo call. */
    private static final class Reached extends RuntimeException { }

    private LoadDataRequest stubPipeline(Long categoryThemeId, Long siteThemeId) {
        LoadDataRequest request = mock(LoadDataRequest.class);

        Lang lang = mock(Lang.class);
        when(lang.getId()).thenReturn(1L);

        Platform platform = mock(Platform.class);
        when(platform.getId()).thenReturn(2L);

        Site site = mock(Site.class);
        when(site.getId()).thenReturn(3L);
        lenient().when(site.getThemeId()).thenReturn(siteThemeId);   // only read on fallback

        CategoryData category = mock(CategoryData.class);
        when(category.getThemeId()).thenReturn(categoryThemeId);

        when(langService.getLangInfo(any(), anyBoolean())).thenReturn(lang);
        when(platformService.getPlatformInfo(any(), anyBoolean())).thenReturn(platform);
        when(siteInfoService.getSiteInfo(any(), anyLong(), anyBoolean())).thenReturn(site);
        when(categoryService.getCategoryInfo(anyLong(), anyLong(), any(), any(), anyLong(), anyBoolean()))
                .thenReturn(category);
        when(siteInfoService.getSitePropList(anyLong(), anyLong(), anyBoolean())).thenReturn(List.of());

        // request fields only read when building the "no theme" error message
        lenient().when(request.getCategory()).thenReturn("home");
        lenient().when(request.getSite()).thenReturn("site1");
        return request;
    }

    private void invoke(LoadDataRequest request) throws Exception {
        service.loadData(request, new ArrayList<Header>(), new HashMap<>(), false);
    }

    @Test
    void usesCategoryThemeWhenAssigned() throws Exception {
        LoadDataRequest request = stubPipeline(5L, 9L);
        when(themeInfoService.getThemeInfo(anyLong(), anyBoolean())).thenThrow(new Reached());

        assertThrows(Reached.class, () -> invoke(request));

        ArgumentCaptor<Long> id = ArgumentCaptor.forClass(Long.class);
        verify(themeInfoService).getThemeInfo(id.capture(), eq(false));
        assertEquals(5L, id.getValue());
    }

    @Test
    void fallsBackToSiteThemeWhenCategoryHasNone() throws Exception {
        LoadDataRequest request = stubPipeline(null, 9L);
        when(themeInfoService.getThemeInfo(anyLong(), anyBoolean())).thenThrow(new Reached());

        assertThrows(Reached.class, () -> invoke(request));

        ArgumentCaptor<Long> id = ArgumentCaptor.forClass(Long.class);
        verify(themeInfoService).getThemeInfo(id.capture(), eq(false));
        assertEquals(9L, id.getValue());
    }

    @Test
    void fallsBackToSiteThemeWhenCategoryThemeIsZero() throws Exception {
        LoadDataRequest request = stubPipeline(0L, 9L);
        when(themeInfoService.getThemeInfo(anyLong(), anyBoolean())).thenThrow(new Reached());

        assertThrows(Reached.class, () -> invoke(request));

        ArgumentCaptor<Long> id = ArgumentCaptor.forClass(Long.class);
        verify(themeInfoService).getThemeInfo(id.capture(), eq(false));
        assertEquals(9L, id.getValue());
    }

    @Test
    void throwsWhenNeitherCategoryNorSiteHasATheme() {
        LoadDataRequest request = stubPipeline(null, null);

        assertThrows(ResourceNotFoundException.class, () -> invoke(request));
        verify(themeInfoService, never()).getThemeInfo(anyLong(), anyBoolean());
    }
}
