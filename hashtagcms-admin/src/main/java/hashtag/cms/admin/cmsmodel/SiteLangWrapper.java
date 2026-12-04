package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.eloquent.scope.LangScope;
import hashtag.cms.core.model.SiteLang;

@EloquentModel
public class SiteLangWrapper extends EloquentWrapper<SiteLang> {

    public SiteLangWrapper() {
        super(SiteLang.class);
        super.addGlobalScope("lang", new LangScope<SiteLang>());
    }
}
