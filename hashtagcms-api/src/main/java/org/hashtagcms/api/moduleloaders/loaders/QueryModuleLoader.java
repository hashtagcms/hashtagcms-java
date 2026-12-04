package org.hashtagcms.api.moduleloaders.loaders;

import org.hashtagcms.api.dto.LoadedModule;
import org.hashtagcms.api.dto.ModuleLoaderContext;
import org.hashtagcms.api.helpers.ModuleLoaderHelper;
import org.hashtagcms.api.mappers.LoadedModuleMapper;
import org.hashtagcms.api.moduleloaders.ModuleLoader;
import org.hashtagcms.core.model.Module;
import org.hashtagcms.core.repo.GenericQueryRepository;
import io.micrometer.common.util.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * Module loader implementation for SQL query-based modules.
 * This loader executes SQL queries specified in the module's data handler
 * and returns the results as module data.
 */
@lombok.extern.slf4j.Slf4j
@Component
public class QueryModuleLoader implements ModuleLoader {

    @Autowired
    private LoadedModuleMapper loadedModuleMapper;

    @Autowired
    private GenericQueryRepository genericQueryRepository;

    @Autowired
    private ModuleLoaderHelper moduleLoaderHelper;

    /**
     * Executes a SQL query specified in the module's data handler and returns the results.
     * The query can include parameters that are replaced with values from the module properties
     * and context before execution.
     *
     * @param module The module to be loaded, containing the SQL query in its data handler
     * @param context The module loader context containing execution parameters
     * @param modulePropsMap Map containing module-specific properties keyed by module ID
     * @param isCacheDown This parameter is not used in this implementation but kept for interface compatibility
     * @return A LoadedModule containing the query results or an error message if the query fails
     */
    @Override
    public LoadedModule load(Module module, ModuleLoaderContext context, Map<Long, Map<String, Object>> modulePropsMap, boolean isCacheDown) {
        final LoadedModule loadedModule = loadedModuleMapper.convertToLoadedModule(module);
        loadedModule.setModuleProps(modulePropsMap.get(module.getId()));

        try {
            final String query = module.getDataHandler();

            if (StringUtils.isBlank(query)) {
                throw new IllegalArgumentException("Query can not be null for query module.");
            }

            final Map<String, Object> args = moduleLoaderHelper.getArgsMap(module, context);

            List<Map<String, Object>> data = genericQueryRepository.runQuery(query, args);
            loadedModule.setData(data);
        } catch (Exception ex) {
            loadedModule.setError(ex.getMessage());
            log.warn("Module not loaded, query module {}", module.getAlias(), ex);
        }

        return loadedModule;
    }
}
