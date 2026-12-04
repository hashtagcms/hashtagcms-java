package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.eloquent.scope.LangScope;
import org.hashtagcms.core.model.StaticModuleContentLang;

@EloquentModel
public class StaticModuleContentLangWrapper extends EloquentWrapper<StaticModuleContentLang> {

    public StaticModuleContentLangWrapper() {
        super(StaticModuleContentLang.class);
        super.addGlobalScope("lang", new LangScope<StaticModuleContentLang>());
    }
}
