package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.model.Lang;

@EloquentModel
public class LangWrapper extends EloquentWrapper<Lang> {

    public LangWrapper() {
        super(Lang.class);
        super.enableSoftDelete();
    }
}
