package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.eloquent.RelationConfig;
import hashtag.cms.core.model.StaticModuleContent;

@EloquentModel
public class StaticModuleContentWrapper extends EloquentWrapper<StaticModuleContent> {

    public StaticModuleContentWrapper(StaticModuleContentLangWrapper staticModuleContentLang, SiteWrapper site) {
        super(StaticModuleContent.class);
        super.enableSiteScope();
        super.hasOne("lang", staticModuleContentLang);
        super.hasMany("langs", staticModuleContentLang, RelationConfig::disableGlobalScope);
        super.belongsTo("site", site);
        super.enableSoftDelete();
    }
}
