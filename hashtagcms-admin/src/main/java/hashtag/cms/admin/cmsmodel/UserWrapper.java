package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.model.User;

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
