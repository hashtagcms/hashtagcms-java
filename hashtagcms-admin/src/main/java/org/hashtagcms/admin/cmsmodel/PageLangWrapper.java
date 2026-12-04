package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.eloquent.scope.LangScope;
import org.hashtagcms.core.model.PageLang;

@EloquentModel
public class PageLangWrapper extends EloquentWrapper<PageLang> {

    public PageLangWrapper() {
        super(PageLang.class);
        super.addGlobalScope("lang", new LangScope<PageLang>());
    }
}
