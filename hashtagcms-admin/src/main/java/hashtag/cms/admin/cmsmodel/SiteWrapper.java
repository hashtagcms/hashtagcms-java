package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.eloquent.RelationConfig;
import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.model.Site;
import org.springframework.beans.factory.annotation.Autowired;

@EloquentModel
public class SiteWrapper extends EloquentWrapper<Site> {

    public SiteWrapper() {
        super(Site.class);
    }

    @Autowired
    public SiteWrapper(SiteLangWrapper siteLang) {
        super(Site.class);
        super.hasOne("lang", siteLang);
        super.hasMany("langs", siteLang, RelationConfig::disableGlobalScope);
    }
}
