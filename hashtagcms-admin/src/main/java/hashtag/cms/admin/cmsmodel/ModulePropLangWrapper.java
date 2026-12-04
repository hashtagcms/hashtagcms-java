package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.eloquent.scope.LangScope;
import hashtag.cms.core.model.ModulePropLang;

@EloquentModel
public class ModulePropLangWrapper extends EloquentWrapper<ModulePropLang> {

    public ModulePropLangWrapper() {
        super(ModulePropLang.class);
        super.addGlobalScope("lang", new LangScope<ModulePropLang>());
    }
}
