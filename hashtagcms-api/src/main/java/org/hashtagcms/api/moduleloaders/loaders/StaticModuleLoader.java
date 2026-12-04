package org.hashtagcms.api.moduleloaders.loaders;

import org.hashtagcms.api.dto.LoadedModule;
import org.hashtagcms.api.dto.ModuleLoaderContext;
import org.hashtagcms.api.mappers.LoadedModuleMapper;
import org.hashtagcms.api.moduleloaders.ModuleLoader;
import org.hashtagcms.core.model.Module;
import org.hashtagcms.core.model.StaticModuleContentLang;
import org.hashtagcms.core.repo.jparepos.StaticModuleContentLangRepository;
import io.micrometer.common.util.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Module loader implementation for static content modules.
 * This loader is responsible for loading modules that display static content
 * stored in CMS, with support for different languages.
 */
@lombok.extern.slf4j.Slf4j
@Component
public class StaticModuleLoader implements ModuleLoader {

    @Autowired
    private LoadedModuleMapper loadedModuleMapper;

    @Autowired
    private StaticModuleContentLangRepository staticModuleContentLangRepository;

    /**
     * Loads static content for a module based on the current language and site context.
     * The content is retrieved from CMS using the module's data handler as an identifier.
     *
     * @param module The module to be loaded
     * @param context The module loader context containing execution parameters
     * @param modulePropsMap Map containing module-specific properties keyed by module ID
     * @param isCacheDown If true, indicates that caching should be bypassed
     * @return A LoadedModule containing the module data or an error message if loading fails
     */
    @Override
    public LoadedModule load(Module module, ModuleLoaderContext context, Map<Long, Map<String, Object>> modulePropsMap, boolean isCacheDown) {
        final LoadedModule loadedModule = loadedModuleMapper.convertToLoadedModule(module);
        loadedModule.setModuleProps(modulePropsMap.get(module.getId()));
        try {
            if (StringUtils.isBlank(module.getDataHandler())) {
                throw new IllegalArgumentException("Data handler can not be null for static module");
            }

            StaticModuleContentLang contentLang = isCacheDown
                    ? staticModuleContentLangRepository.findBySiteIdModuleAliasAndLang(context.getSiteId(), module.getDataHandler(), context.getLangId())
                    : staticModuleContentLangRepository.findBySiteIdModuleAliasAndLangCached(context.getSiteId(), module.getDataHandler(), context.getLangId());

            // A static module's payload IS its rendered content string (view is
            // "no-view-needed"). Expose the content, not the JPA entity — the entity
            // carries a lazy StaticModuleContent proxy that would trigger a
            // LazyInitializationException when read after the session closes (rendering).
            loadedModule.setData(contentLang != null ? contentLang.getContent() : "");
        } catch (Exception ex) {
            loadedModule.setError(ex.getMessage());
            log.warn("Module not loaded, static module {}", module.getAlias(), ex);
        }

        return loadedModule;
    }
}
