package org.hashtagcms.api.mappers;

import org.hashtagcms.api.dto.SiteData;
import org.hashtagcms.core.model.Site;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface SiteDataMapper {

    SiteData convert(Site site);
}
