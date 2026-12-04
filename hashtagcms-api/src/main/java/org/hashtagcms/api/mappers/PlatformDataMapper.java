package org.hashtagcms.api.mappers;

import org.hashtagcms.api.dto.LangData;
import org.hashtagcms.api.dto.PlatformData;
import org.hashtagcms.core.model.Lang;
import org.hashtagcms.core.model.Platform;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface PlatformDataMapper {

    PlatformData convert(Platform platform);
}
