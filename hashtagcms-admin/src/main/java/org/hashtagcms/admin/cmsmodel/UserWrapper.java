package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.model.User;

@EloquentModel
public class UserWrapper extends EloquentWrapper<User> {

    public UserWrapper(RoleWrapper roles, SiteWrapper sites) {
        super(User.class);
        super.belongsToMany("roles", roles);
        super.belongsToMany("sites", sites);
        super.enableSoftDelete();
        // Never send these to the admin UI (edit form JSON, getInfo, listings) or let the
        // admin search filter on them.
        super.hidden("password", "remember_token");
    }
}
