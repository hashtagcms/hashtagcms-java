package hashtag.cms.api.mappers;

import hashtag.cms.api.constants.Constants;
import hashtag.cms.api.dto.HookDataWithModule;
import hashtag.cms.core.model.Hook;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

@Mapper(componentModel = "spring")
public interface HookDataWithModuleMapper {

    @Mapping(source = "alias", target = "placeholder", qualifiedByName = "customPlaceholder")
    HookDataWithModule convert(Hook hook);

    @Named("customPlaceholder")
    default String customPlaceholder(String alias) {
        return Constants.HOOK_PLACEHOLDER_PREFIX + alias + Constants.HOOK_PLACEHOLDER_SUFFIX;
    }
}
