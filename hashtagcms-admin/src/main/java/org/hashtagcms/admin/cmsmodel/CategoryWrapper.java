package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.eloquent.RelationConfig;
import org.hashtagcms.core.model.Category;

@EloquentModel
public class CategoryWrapper extends EloquentWrapper<Category> {

    public CategoryWrapper(CategoryLangWrapper categoryLang, SiteWrapper site) {
        super(Category.class);
        super.enableSiteScope();
        super.hasOne("lang", categoryLang);
        super.hasMany("langs", categoryLang, RelationConfig::disableGlobalScope);
        super.belongsTo("site", site);
        super.enableSoftDelete();
    }
}
