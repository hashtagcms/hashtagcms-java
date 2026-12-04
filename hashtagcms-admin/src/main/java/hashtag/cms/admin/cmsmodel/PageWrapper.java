package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.eloquent.RelationConfig;
import hashtag.cms.core.model.Page;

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
