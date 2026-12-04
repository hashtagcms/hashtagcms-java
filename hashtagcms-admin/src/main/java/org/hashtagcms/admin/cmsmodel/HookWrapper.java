package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.model.Hook;

@EloquentModel
public class HookWrapper extends EloquentWrapper<Hook> {

    public HookWrapper() {
        super(Hook.class);
        super.enableSoftDelete();
    }
}
