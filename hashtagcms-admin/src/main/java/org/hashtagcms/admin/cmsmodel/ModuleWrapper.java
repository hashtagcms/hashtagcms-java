package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.model.Module;

@EloquentModel
public class ModuleWrapper extends EloquentWrapper<Module> {

    public ModuleWrapper() {
        super(Module.class);
        super.enableSiteScope();
        super.enableSoftDelete();
    }
}
