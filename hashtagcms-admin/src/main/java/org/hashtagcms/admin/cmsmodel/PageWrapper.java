package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.eloquent.RelationConfig;
import org.hashtagcms.core.model.Page;

@EloquentModel
public class PageWrapper extends EloquentWrapper<Page> {

    public PageWrapper(PageLangWrapper pageLang, CategoryWrapper category, PlatformWrapper platform, SiteWrapper site) {
        super(Page.class);
        super.enableSiteScope();
        super.hasOne("lang", pageLang);
        super.hasMany("langs", pageLang, RelationConfig::disableGlobalScope);
        super.belongsTo("category", category);
        super.belongsTo("platform", platform);
        super.belongsTo("site", site);
        super.enableSoftDelete();
    }
}
