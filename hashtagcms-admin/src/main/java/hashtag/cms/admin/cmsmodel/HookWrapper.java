package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.model.Hook;

@EloquentModel
public class HookWrapper extends EloquentWrapper<Hook> {

    public HookWrapper() {
        super(Hook.class);
        super.enableSoftDelete();
    }
}
