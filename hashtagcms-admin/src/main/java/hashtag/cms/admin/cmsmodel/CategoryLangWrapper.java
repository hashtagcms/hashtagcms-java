package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.eloquent.scope.LangScope;
import hashtag.cms.core.model.CategoryLang;

@EloquentModel
public class CategoryLangWrapper extends EloquentWrapper<CategoryLang> {

    public CategoryLangWrapper() {
        super(CategoryLang.class);
        super.addGlobalScope("lang", new LangScope<CategoryLang>());
    }
}
