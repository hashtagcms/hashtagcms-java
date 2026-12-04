package hashtag.cms.api.mappers;


import hashtag.cms.api.dto.SiteTitleData;
import hashtag.cms.core.model.Site;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface SiteTitleMapper {

    SiteTitleData convert(Site site);
}
