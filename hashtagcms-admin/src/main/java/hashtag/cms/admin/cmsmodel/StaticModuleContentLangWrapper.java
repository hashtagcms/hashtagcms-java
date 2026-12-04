package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.eloquent.scope.LangScope;
import hashtag.cms.core.model.StaticModuleContentLang;

@EloquentModel
public class StaticModuleContentLangWrapper extends EloquentWrapper<StaticModuleContentLang> {

    public StaticModuleContentLangWrapper() {
        super(StaticModuleContentLang.class);
        super.addGlobalScope("lang", new LangScope<StaticModuleContentLang>());
    }
}
