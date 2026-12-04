package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.eloquent.scope.LangScope;
import org.hashtagcms.core.model.CategoryLang;

@EloquentModel
public class CategoryLangWrapper extends EloquentWrapper<CategoryLang> {

    public CategoryLangWrapper() {
        super(CategoryLang.class);
        super.addGlobalScope("lang", new LangScope<CategoryLang>());
    }
}
