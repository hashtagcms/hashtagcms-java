package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.eloquent.scope.LangScope;
import org.hashtagcms.core.model.ModulePropLang;

@EloquentModel
public class ModulePropLangWrapper extends EloquentWrapper<ModulePropLang> {

    public ModulePropLangWrapper() {
        super(ModulePropLang.class);
        super.addGlobalScope("lang", new LangScope<ModulePropLang>());
    }
}
