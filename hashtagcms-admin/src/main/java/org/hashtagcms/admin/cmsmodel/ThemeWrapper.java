package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.model.Theme;

@EloquentModel
public class ThemeWrapper extends EloquentWrapper<Theme> {

    public ThemeWrapper(SiteWrapper site) {
        super(Theme.class);
        super.enableSiteScope();
        super.belongsTo("site", site);
        super.enableSoftDelete();
    }
}
