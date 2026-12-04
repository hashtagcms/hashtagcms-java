package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.model.ModuleType;

@EloquentModel
public class ModuleTypeWrapper extends EloquentWrapper<ModuleType> {

    public ModuleTypeWrapper() {
        super(ModuleType.class);
        super.enableSoftDelete();
    }
}
