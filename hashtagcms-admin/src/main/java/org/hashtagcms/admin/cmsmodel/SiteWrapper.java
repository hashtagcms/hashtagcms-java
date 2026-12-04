package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.eloquent.RelationConfig;
import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.model.Site;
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
