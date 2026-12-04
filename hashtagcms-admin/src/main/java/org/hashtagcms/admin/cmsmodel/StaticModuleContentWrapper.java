package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.eloquent.RelationConfig;
import org.hashtagcms.core.model.StaticModuleContent;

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
