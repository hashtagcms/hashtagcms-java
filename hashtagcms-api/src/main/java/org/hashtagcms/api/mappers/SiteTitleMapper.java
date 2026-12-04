package org.hashtagcms.api.mappers;


import org.hashtagcms.api.dto.SiteTitleData;
import org.hashtagcms.core.model.Site;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface SiteTitleMapper {

    SiteTitleData convert(Site site);
}
