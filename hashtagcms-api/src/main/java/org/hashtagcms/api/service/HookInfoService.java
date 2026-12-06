package org.hashtagcms.api.service;

import org.hashtagcms.api.dto.*;
import org.hashtagcms.api.mappers.HookDataWithModuleMapper;
import org.hashtagcms.api.mappers.LoadedModuleMapper;
import org.hashtagcms.support.exceptions.ErrorCode;
import org.hashtagcms.support.exceptions.ResourceNotFoundException;
import org.hashtagcms.core.model.*;
import org.hashtagcms.core.model.Module;
import org.hashtagcms.core.repo.jparepos.HookRepository;
import org.hashtagcms.core.repo.jparepos.ModulePropsRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.ObjectUtils;

import java.util.*;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.function.Function;

@lombok.extern.slf4j.Slf4j
@Service
public class HookInfoService {

    @Autowired
    private HookRepository hookRepository;

    @Autowired
    private ModuleInfoService moduleInfoService;

    @Autowired
    private ModulePropsRepository modulePropsRepository;

    @Autowired
    private ComputeModuleService computeModuleService;

    @Autowired
    private  HookDataWithModuleMapper hookDataWithModuleMapper;

    @Autowired
    private LoadedModuleMapper moduleMapper;

    /**
     * Loads hook data with associated modules for the specified site, platform, and category.
     * This method retrieves hook information, loads associated modules asynchronously,
     * and returns a list of hooks with their corresponding module data.
     *
     * @param site The site for which to load hook data
     * @param platform The platform for which to load hook data
     * @param categoryData The category data containing category-specific information
     * @param lang The language for which to load hook data
     * @param aliases List of hook aliases to load
     * @param context The module loader context containing execution parameters
     * @param isCacheDown Flag indicating if cache should be bypassed
     * @return List of HookDataWithModule containing hook information with associated modules
     * @throws Exception if there's an error loading hook data or associated modules
     */
    public List<HookDataWithModule> loadHookData(final Site site, final Platform platform,
                                               final CategoryData categoryData,
                                               final Lang lang,
                                               final List<String> aliases,
                                               final ModuleLoaderContext context,
                                               final boolean isCacheDown) throws Exception {
        Map<String, Integer> orderMap = getAliasOrderMap(aliases);
        List<Hook> hooks = getHookInfoWithAliases(aliases, isCacheDown)
                .stream().sorted(Comparator.comparing(hook -> orderMap.get(hook.getAlias())))
                .toList();
        List<Long> hookIds = hooks.stream().map(Hook::getId).toList();
        List<ModuleSite> moduleSites = moduleInfoService.getModuleSitesForHookIds(site, platform, categoryData, hookIds, isCacheDown);
        List<Long> moduleIds = moduleSites.stream().map(ms -> ms.getModuleSitePk().getModuleId()).toList();
        if (moduleIds.isEmpty()) {
            // PHP DataLoader: a category with no modules on its hooks still renders (empty hooks), it is not a 404.
            return createHookData(List.of(), moduleSites, hooks);
        }
        List<Module> modules  = moduleInfoService.getModules(site, platform, categoryData, moduleIds, isCacheDown);
        log.debug("Loaded modules: {}", modules);

        List<ModuleProp> moduleProps = moduleInfoService.getModuleProps(site, platform, lang, moduleIds, isCacheDown);
        Map<Long, Map<String, Object>> modulePropMap = moduleInfoService.createModulePropsMap(moduleProps);
        List<Future<LoadedModule>> futures = computeModuleService.loadModules(modules, moduleSites,
                context, modulePropMap, isCacheDown);
        return createHookData(futures, moduleSites, hooks);
    }

    /**
     * Private Helper Function.
     * Creates a list of HookDataWithModule by processing the loaded module futures and their relationships.
     * This method maps the asynchronous module loading results to their respective hooks.
     *
     * @param futures List of Future objects representing asynchronous module loading operations
     * @param moduleSites List of module-site entities.
     * @param hooks List of hooks to be associated with the loaded modules
     * @return List of HookDataWithModule containing hooks with their associated module data
     * @throws Exception if there's an error processing the futures or creating the hook data
     */
    private List<HookDataWithModule> createHookData(final List<Future<LoadedModule>> futures,
                                                  final List<ModuleSite> moduleSites,
                                                  final List<Hook> hooks) throws Exception {

        final Map<Long, LoadedModule> moduleLookupMap = new HashMap<>();

        for (Future<LoadedModule> future : futures) {
            LoadedModule loadedModule;
            try {
                loadedModule = future.get();
                moduleLookupMap.put(loadedModule.getId(), loadedModule);
            } catch (ExecutionException | InterruptedException ex) {
                throw (Exception) ex.getCause();
            }
        }

        final Map<Long, Set<Long>> hookModuleMapping = new HashMap<>();
        moduleSites.forEach(ms -> {
            Set<Long> ids = hookModuleMapping.computeIfAbsent(ms.getModuleSitePk().getHookId(), key -> new java.util.TreeSet<>());
            ids.add(ms.getModuleSitePk().getModuleId());
        });

        List<HookDataWithModule> hookDataWithModuleList = new ArrayList<>();

        hooks.forEach(hook -> {
            HookDataWithModule hookDataWithModule = hookDataWithModuleMapper.convert(hook);
            Set<Long> ids = hookModuleMapping.get(hook.getId());

            if (!CollectionUtils.isEmpty(ids)) {
                List<ModuleData> moduleDataList = new ArrayList<>();

                for (Long id : ids) {
                    LoadedModule loadedModule = moduleLookupMap.get(id);
                    if (loadedModule != null) {
                        ModuleData moduleData = moduleMapper.convertToModuleData(loadedModule);
                        ModuleFlags.exposeAsPhp(moduleData, isLocalEnvironment());
                        moduleData.setIsContentFound(ModuleFlags.isContentFound(moduleData));
                        moduleDataList.add(moduleData);
                    }
                }

                // As PHP: by position, and equal positions by module id (module_site's primary key order). The ids
                // are walked in ascending order and the sort is stable.
                moduleDataList.sort(Comparator.comparing(ModuleData::getPosition));
                hookDataWithModule.setModules(moduleDataList);
            }
            hookDataWithModuleList.add(hookDataWithModule);
        });

        return hookDataWithModuleList;
    }

    /**
     * Private Helper Function.
     * Retrieves hook information for the given aliases from CMS.
     *
     * @param aliases List of hook aliases to retrieve
     * @param isCachedDown If true, bypasses the cache and retrieves directly from the database
     * @return List of Hook objects containing hook information
     * @throws ResourceNotFoundException if no hooks are found for the given aliases
     */
    private List<Hook> getHookInfoWithAliases(final List<String> aliases, final boolean isCachedDown) {
        List<Hook> hooks = isCachedDown
                ? hookRepository.findAllByAliases(aliases)
                : hookRepository.findAllByAliasesCached(aliases);

        if (CollectionUtils.isEmpty(hooks)) {
            throw new ResourceNotFoundException(ErrorCode.RESOURCE_NOT_FOUND,
                    String.format("No hooks found for aliases [%s]", aliases));
        }

        return hooks;
    }

    /**
     * Private Helper Function.
     * Creates a mapping of hook aliases to their respective positions in the input list.
     * This method is used to maintain the original order of hooks when they are processed.
     *
     * @param aliases List of hook aliases in the desired order
     * @return Map of hook aliases vs their 0-based positions in the input list
     */
    private Map<String, Integer> getAliasOrderMap(final List<String> aliases) {
        Map<String, Integer> orderMap = new HashMap<>();

        for (int i = 0; i < aliases.size(); i++) {
            orderMap.put(aliases.get(i), i);
        }

        return orderMap;
    }

    @Autowired(required = false)
    private org.springframework.core.env.Environment environment;

    /** A {@code local} or {@code dev} Spring profile, PHP's {@code APP_ENV=local}. */
    private boolean isLocalEnvironment() {
        return environment != null && environment.acceptsProfiles(org.springframework.core.env.Profiles.of("local", "dev"));
    }
}
