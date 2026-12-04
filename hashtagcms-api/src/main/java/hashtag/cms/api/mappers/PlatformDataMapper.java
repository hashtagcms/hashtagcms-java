package hashtag.cms.api.mappers;

import hashtag.cms.api.dto.LangData;
import hashtag.cms.api.dto.PlatformData;
import hashtag.cms.core.model.Lang;
import hashtag.cms.core.model.Platform;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface PlatformDataMapper {

    PlatformData convert(Platform platform);
}
