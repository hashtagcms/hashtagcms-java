package org.hashtagcms.api.mappers;

import org.hashtagcms.api.dto.ThemeData;
import org.hashtagcms.core.model.Theme;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface ThemeDataMapper {

    ThemeData convert(Theme theme);
}
