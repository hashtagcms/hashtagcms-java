package hashtag.cms.api.mappers;

import hashtag.cms.api.constants.Constants;
import hashtag.cms.api.dto.LoadedModule;
import hashtag.cms.api.dto.ModuleData;
import hashtag.cms.core.model.Module;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

@Mapper(componentModel = "spring")
public interface LoadedModuleMapper {

    @Mapping(source = "module.alias", target = "placeholder", qualifiedByName = "customPlaceholder")
    LoadedModule convertToLoadedModule(Module module);

    @Named("customPlaceholder")
    default String customPlaceholder(String alias) {
        return Constants.HOOK_PLACEHOLDER_PREFIX + alias + Constants.HOOK_PLACEHOLDER_SUFFIX;
    }

    ModuleData convertToModuleData(LoadedModule loadedModule);

}
