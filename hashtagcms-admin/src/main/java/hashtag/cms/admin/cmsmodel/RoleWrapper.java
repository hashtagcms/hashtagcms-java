package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.model.Role;

@EloquentModel
public class RoleWrapper extends EloquentWrapper<Role> {

    public RoleWrapper(PermissionWrapper permissions) {
        super(Role.class);
        super.belongsToMany("permissions", permissions);
        super.enableSoftDelete();
    }
}
