package org.hashtagcms.api.mappers;

import org.hashtagcms.api.dto.LangData;
import org.hashtagcms.core.model.Lang;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface LangDataMapper {

    LangData convert(Lang lang);
}
