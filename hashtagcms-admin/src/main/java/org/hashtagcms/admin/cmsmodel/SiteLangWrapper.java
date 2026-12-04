package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.eloquent.scope.LangScope;
import org.hashtagcms.core.model.SiteLang;

@EloquentModel
public class SiteLangWrapper extends EloquentWrapper<SiteLang> {

    public SiteLangWrapper() {
        super(SiteLang.class);
        super.addGlobalScope("lang", new LangScope<SiteLang>());
    }
}
