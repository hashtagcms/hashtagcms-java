package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.model.Permission;

@EloquentModel
public class PermissionWrapper extends EloquentWrapper<Permission> {

    public PermissionWrapper() {
        super(Permission.class);
        super.enableSoftDelete();
    }
}
