package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.eloquent.RelationConfig;
import hashtag.cms.core.model.Category;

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
