package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.model.Role;

@EloquentModel
public class RoleWrapper extends EloquentWrapper<Role> {

    public RoleWrapper(PermissionWrapper permissions) {
        super(Role.class);
        super.belongsToMany("permissions", permissions);
        super.enableSoftDelete();
    }
}
