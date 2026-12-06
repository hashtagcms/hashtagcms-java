package org.hashtagcms.api.service;

import org.hashtagcms.api.dto.CategoryData;
import org.hashtagcms.api.dto.LoadedModule;
import org.hashtagcms.api.dto.ModuleData;
import org.hashtagcms.api.dto.ModuleLoaderContext;
import org.hashtagcms.api.mappers.LoadedModuleMapper;
import org.hashtagcms.support.exceptions.ErrorCode;
import org.hashtagcms.support.exceptions.ResourceNotFoundException;
import org.hashtagcms.core.model.*;
import org.hashtagcms.core.model.Module;
import org.hashtagcms.core.repo.jparepos.ModulePropsRepository;
import org.hashtagcms.core.repo.jparepos.ModuleRepository;
import org.hashtagcms.core.repo.jparepos.ModuleSiteRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.util.*;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;

/**
 * Service class responsible for retrieving and processing module-related data from CMS.
 */
@Service
public class ModuleInfoService {

    @Autowired
    private ModuleSiteRepository moduleSiteRepository;

    @Autowired
    private ModuleRepository moduleRepository;

    @Autowired
    private ModulePropsRepository modulePropsRepository;

    @Autowired
    private ComputeModuleService computeModuleService;

    @Autowired
    private LoadedModuleMapper moduleMapper;

    /**
     * Resolves {@code {{env.*}}} placeholders in module-property values against the
     * current environment (e.g. per-environment service URLs stored once).
     */
    @Autowired
    private org.hashtagcms.support.util.PlaceholderResolver placeholderResolver;

    /**
     * Loads module data asynchronously for the specified site, platform, and language.
     * This method retrieves modules by their aliases, fetches their properties, and loads
     * the module data using the provided context.
     *
     * @param site The site for which to load module data
     * @param platform The platform for which to load module data
     * @param lang The language for which to load module data
     * @param aliases List of module aliases to load
     * @param context The module loader context containing execution parameters
     * @param isCacheDown Flag indicating whether to bypass the cache
     * @return List of ModuleData containing the loaded module information
     * @throws Exception if there's an error loading the module data or processing the futures
     * @throws ResourceNotFoundException if no modules are found for the given aliases
     */
    public List<ModuleData> loadModuleData(final Site site, final Platform platform,
                                         final Lang lang,
                                         final List<String> aliases,
                                         final ModuleLoaderContext context,
                                         final boolean isCacheDown) throws Exception {

        List<Module> modules = getModuleFromAliases(aliases, isCacheDown);
        List<Long> moduleIds = modules.stream().map(Module::getId).toList();
        List<ModuleProp> moduleProps = getModuleProps(site, platform, lang, moduleIds, isCacheDown);
        Map<Long, Map<String, Object>> modulePropMap = createModulePropsMap(moduleProps);
        List<Future<LoadedModule>> futures = computeModuleService.loadModules(modules, Collections.emptyList(),
                context, modulePropMap, isCacheDown);

        List<ModuleData> moduleDataList = new ArrayList<>();
        for (Future<LoadedModule> future : futures) {

            try {
                LoadedModule loadedModule = future.get();
                ModuleData moduleData = moduleMapper.convertToModuleData(loadedModule);
                ModuleFlags.exposeAsPhp(moduleData, isLocalEnvironment());
                moduleDataList.add(moduleData);
            } catch (ExecutionException | InterruptedException ex) {
                throw (Exception) ex.getCause();
            }
        }

        return moduleDataList;
    }

    /**
     * Retrieves modules entities for given module aliases from CMS.
     *
     * @param aliases List of module aliases to retrieve
     * @param isCacheDown If true, bypasses the cache and retrieves directly from the database
     * @return List of Module entities matching the provided aliases
     * @throws ResourceNotFoundException if no modules are found for the given aliases
     */
    public List<Module> getModuleFromAliases(List<String> aliases, boolean isCacheDown) {
        List<Module> modules = isCacheDown
                ? moduleRepository.findAllByAliases(aliases)
                : moduleRepository.findAllByAliasesCached(aliases);

        if (CollectionUtils.isEmpty(modules)) {
            throw new ResourceNotFoundException(ErrorCode.RESOURCE_NOT_FOUND,
                    String.format("No modules found for aliases [%s]", aliases));
        }

        return modules;
    }

    /**
     * Retrieves module-site entity for the specified site, platform, category, and hook IDs from CMS.
     * The entity maps a relationship between site, platform, category, module and hook
     * @see ModuleSite
     *
     * @param site The site for which to retrieve module mappings
     * @param platform The platform for which to retrieve module mappings
     * @param categoryData The category data containing category-specific information
     * @param hookIds List of hook IDs for which to retrieve modules
     * @param isCacheDown If true, bypasses the cache and retrieves directly from the database
     * @return List of ModuleSite entities; empty when no module is assigned to these hooks.
     */
    public List<ModuleSite> getModuleSitesForHookIds(final Site site, final Platform platform,
                                                    final CategoryData categoryData,
                                                    final List<Long> hookIds,
                                                    final boolean isCacheDown) {
        List<ModuleSite> moduleSites = isCacheDown
                ? moduleSiteRepository.findByModuleSite(site.getId(), platform.getId(), categoryData.getId(), hookIds)
                : moduleSiteRepository.findByModuleSiteCached(site.getId(), platform.getId(), categoryData.getId(), hookIds);

        // PHP getModulesByHook: no modules on the hooks is an empty list, not an error, so the page still renders.
        return moduleSites == null ? List.of() : moduleSites;
    }

    /**
     * Retrieves modules by their IDs for the specified site, platform, and category from CMS.
     *
     * @param site The site for which to retrieve modules
     * @param platform The platform for which to retrieve modules
     * @param category The category data containing category-specific information
     * @param modulesIds List of module IDs to retrieve
     * @param isCacheDown If true, bypasses the cache and retrieves directly from the database
     * @return List of Module entities matching the provided IDs
     * @throws ResourceNotFoundException if no modules are found for the given criteria
     */
    public List<Module> getModules(final Site site, final Platform platform,
                                 final CategoryData category,
                                 final List<Long> modulesIds,
                                 final boolean isCacheDown) {
       List<Module> modules = isCacheDown
               ? moduleRepository.findAllByIds(modulesIds)
               : moduleRepository.findAllByIdsCached(modulesIds);

        if (CollectionUtils.isEmpty(modules)) {
            throw new ResourceNotFoundException(String.format("No modules found for "
                            + "site id: %s, platform id: %s, category id: %s and module ids: %s",
                    site.getId(), platform.getId(), category.getId(), modulesIds));
        }

        return modules;
    }

    /**
     * Retrieves module properties for modules.
     *
     * @param site The site for which to retrieve module properties
     * @param platform The platform for which to retrieve module properties
     * @param lang The language for which to retrieve module properties
     * @param moduleIds List of module IDs for which to retrieve properties
     * @param isCacheDown If true, bypasses the cache and retrieves directly from the database
     * @return List of ModuleProp entities containing the module properties
     */
    public List<ModuleProp> getModuleProps(final Site site, final Platform platform,
                                         final Lang lang, final List<Long> moduleIds,
                                         final boolean isCacheDown) {
        return isCacheDown
                ? modulePropsRepository.findAllByModuleIds(moduleIds, site.getId(), platform.getId(), lang.getId())
                : modulePropsRepository.findAllByModuleIdsCached(moduleIds, site.getId(), platform.getId(), lang.getId());
    }

    /**
     * Creates a nested map of module properties organized by module ID and prop name.
     *
     * @param moduleProps List of ModuleProp entities to be transformed into a map
     * @return Nested map of module properties organized by module ID and prop name.
     */
    public Map<Long, Map<String, Object>> createModulePropsMap(final List<ModuleProp> moduleProps) {
        Map<Long, Map<String, Object>> mp = new HashMap<>();
        moduleProps.forEach(prop -> {
            Map<String, Object> keyValueMap = mp.computeIfAbsent(prop.getModuleId(), key -> new HashMap<>());
            keyValueMap.put(prop.getName(), placeholderResolver.resolve(prop.getValue()));
        });
        return mp;
    }

    @Autowired(required = false)
    private org.springframework.core.env.Environment environment;

    /** A {@code local} or {@code dev} Spring profile, PHP's {@code APP_ENV=local}. */
    private boolean isLocalEnvironment() {
        return environment != null && environment.acceptsProfiles(org.springframework.core.env.Profiles.of("local", "dev"));
    }
}
