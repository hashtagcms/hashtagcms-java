package org.hashtagcms.api.mappers;

import org.hashtagcms.api.constants.Constants;
import org.hashtagcms.api.dto.LoadedModule;
import org.hashtagcms.api.dto.ModuleData;
import org.hashtagcms.core.model.Module;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

@Mapper(componentModel = "spring")
public interface LoadedModuleMapper {

    @Mapping(source = "module.alias", target = "placeholder", qualifiedByName = "customPlaceholder")
    LoadedModule convertToLoadedModule(Module module);

    @Named("customPlaceholder")
    default String customPlaceholder(String alias) {
        return Constants.MODULE_PLACEHOLDER_PREFIX + alias + Constants.HOOK_PLACEHOLDER_SUFFIX; // PHP: %{cms.module.<alias>}%
    }

    ModuleData convertToModuleData(LoadedModule loadedModule);

}
