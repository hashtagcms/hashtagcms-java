package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.model.ModuleType;

@EloquentModel
public class ModuleTypeWrapper extends EloquentWrapper<ModuleType> {

    public ModuleTypeWrapper() {
        super(ModuleType.class);
        super.enableSoftDelete();
    }
}
