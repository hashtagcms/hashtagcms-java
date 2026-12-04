package hashtag.cms.api.mappers;

import hashtag.cms.api.dto.LangData;
import hashtag.cms.core.model.Lang;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface LangDataMapper {

    LangData convert(Lang lang);
}
