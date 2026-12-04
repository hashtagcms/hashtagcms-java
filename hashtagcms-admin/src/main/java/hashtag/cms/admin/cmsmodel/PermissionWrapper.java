package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.model.Permission;

@EloquentModel
public class PermissionWrapper extends EloquentWrapper<Permission> {

    public PermissionWrapper() {
        super(Permission.class);
        super.enableSoftDelete();
    }
}
