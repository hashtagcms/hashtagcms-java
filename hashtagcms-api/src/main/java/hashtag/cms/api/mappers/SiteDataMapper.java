package hashtag.cms.api.mappers;

import hashtag.cms.api.dto.SiteData;
import hashtag.cms.core.model.Site;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface SiteDataMapper {

    SiteData convert(Site site);
}
