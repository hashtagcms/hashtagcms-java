package org.hashtagcms.api.service;

import org.hashtagcms.api.dto.*;
import org.hashtagcms.api.mappers.ThemeDataMapper;
import org.hashtagcms.support.exceptions.ErrorCode;
import org.hashtagcms.support.exceptions.ResourceNotFoundException;
import org.hashtagcms.core.model.*;
import org.hashtagcms.core.repo.jparepos.ThemeRepository;
import io.micrometer.common.util.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Service class responsible for retrieving and processing theme-related data from CMS.
 */
@Service
public class ThemeInfoService {

    private static final String CMS_HOOK_PATTERN = "%\\{cms\\.hook\\..*\\}%";
    private static final String CMS_MODULE_PATTERN = "%\\{cms\\.module\\..*\\}%";

    @Autowired
    private ThemeRepository themeRepository;

    @Autowired
    private ThemeDataMapper themeDataMapper;

    @Autowired
    private HookInfoService hookInfoService;

    @Autowired
    private ModuleInfoService moduleInfoService;

    /**
     * Retrieves theme information for given theme id.
     * @param themeId The ID of the theme to retrieve
     * @param isCacheDown If true, bypasses the cache and retrieves directly from the database
     * @return Theme entity
     * @throws ResourceNotFoundException if no theme is found with the specified ID
     */
    public Theme getThemeInfo(final long themeId, final boolean isCacheDown) {
        Theme theme = isCacheDown
                ? themeRepository.findThemeById(themeId)
                : themeRepository.findThemeByIdCached(themeId);

        if (theme == null) {
            throw new ResourceNotFoundException(ErrorCode.RESOURCE_NOT_FOUND,
                    String.format("Theme not found for id %s", themeId));
        }

        return theme;
    }

    /**
     * Computes the ThemeData with hooks and modules.
     *
     * @param lang Language entity (e.g. en, hi) for which data is to be loaded.
     * @param categoryData Category entity (e.g. home ) for which data is to be loaded.
     * @param site Site entity for which data is to be loaded.
     * @param platform Platform entity (e.g. android, ios, web) entity for which data is to be loaded.
     * @param theme Page theme for which data is to be loaded.
     * @param context The module loader context containing parameters,
     *                headers and other info required to compute hooks and modules.
     * @param isCacheDown If true, bypasses the cache when loading hooks and modules
     * @return ThemeData containing the computed theme data with hooks and modules
     * @throws Exception if there's an error loading hooks or modules
     */
    public ThemeData computeThemeData(final Lang lang, final CategoryData categoryData,
                                    final Site site, final Platform platform,
                                    final Theme theme, final ModuleLoaderContext context,
                                    final boolean isCacheDown) throws Exception {
        ThemeData themeData = themeDataMapper.convert(theme);
        final ThemePlaceholders placeholders = parseTheme(theme);

        if (!CollectionUtils.isEmpty(placeholders.getHookPlaceholders())) {
            List<String> hookAliases = placeholders.getHookPlaceholders().stream()
                    .map(Placeholder::getAlias)
                    .toList();

            final List<HookDataWithModule> hookDataWithModules = hookInfoService.loadHookData(site,
                    platform, categoryData, lang, hookAliases, context, isCacheDown);
            themeData.setHooks(hookDataWithModules);
        }

        if (!CollectionUtils.isEmpty(placeholders.getModulePlaceholders())) {
            List<String> moduleAliases = placeholders.getModulePlaceholders().stream()
                    .map(Placeholder::getAlias)
                    .toList();
            final List<ModuleData> moduleDataList = moduleInfoService.loadModuleData(site, platform, lang,
                    moduleAliases, context, isCacheDown);
            themeData.setModules(moduleDataList);
        }

        return themeData;
    }

    /**
     * Private Helper Function.
     * Parses a theme's skeleton to extract hook and module placeholders.
     *
     * @param theme The theme to parse
     * @return ThemePlaceholders containing lists of hook and module placeholders
     * @throws RuntimeException if the theme skeleton is blank or null
     */
    private ThemePlaceholders parseTheme(final Theme theme) {
        final String skeleton = theme.getSkeleton();

        if (StringUtils.isBlank(skeleton)) {
            throw new RuntimeException("Theme skeleton can not be blank or null");
        }


        Pattern hookRegex = Pattern.compile(CMS_HOOK_PATTERN);
        Matcher hookRegexMatcher = hookRegex.matcher(skeleton);
        List<String> hooksMatches = new ArrayList<>();

        while(hookRegexMatcher.find()) {
            hooksMatches.add(hookRegexMatcher.toMatchResult().group());
        }

        final List<Placeholder> hookPlaceholders = hooksMatches
                .stream().map(hookMatch -> new Placeholder(hookMatch.substring(11, hookMatch.indexOf("}%")), hookMatch))
                .toList();

        Pattern moduleRegex = Pattern.compile(CMS_MODULE_PATTERN);
        Matcher moduleRegexMatcher = moduleRegex.matcher(skeleton);
        List<String> moduleMatches = new ArrayList<>();
        while(moduleRegexMatcher.find()) {
            moduleMatches.add(moduleRegexMatcher.toMatchResult().group());
        }

        final List<Placeholder> modulePlaceholders = moduleMatches
                .stream().map(moduleMatch -> new Placeholder(moduleMatch.substring(13, moduleMatch.indexOf("}%")), moduleMatch))
                .toList();

        return ThemePlaceholders.builder()
                .hookPlaceholders(hookPlaceholders)
                .modulePlaceholders(modulePlaceholders)
                .build();
    }
}
