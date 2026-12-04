package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.model.Festival;

@EloquentModel
public class FestivalWrapper extends EloquentWrapper<Festival> {

    public FestivalWrapper() {
        super(Festival.class);
        super.enableSiteScope();
        super.enableSoftDelete();
    }
}
