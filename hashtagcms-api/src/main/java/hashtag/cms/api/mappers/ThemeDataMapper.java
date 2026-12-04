package hashtag.cms.api.mappers;

import hashtag.cms.api.dto.ThemeData;
import hashtag.cms.core.model.Theme;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface ThemeDataMapper {

    ThemeData convert(Theme theme);
}
