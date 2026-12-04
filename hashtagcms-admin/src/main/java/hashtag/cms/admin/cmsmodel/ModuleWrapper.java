package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.model.Module;

@EloquentModel
public class ModuleWrapper extends EloquentWrapper<Module> {

    public ModuleWrapper() {
        super(Module.class);
        super.enableSiteScope();
        super.enableSoftDelete();
    }
}
