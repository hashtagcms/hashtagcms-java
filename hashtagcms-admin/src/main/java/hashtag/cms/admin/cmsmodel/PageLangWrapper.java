package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.eloquent.scope.LangScope;
import hashtag.cms.core.model.PageLang;

@EloquentModel
public class PageLangWrapper extends EloquentWrapper<PageLang> {

    public PageLangWrapper() {
        super(PageLang.class);
        super.addGlobalScope("lang", new LangScope<PageLang>());
    }
}
