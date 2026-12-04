package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.model.Platform;

@EloquentModel
public class PlatformWrapper extends EloquentWrapper<Platform> {

    public PlatformWrapper(SiteWrapper site) {
        super(Platform.class);
        super.belongsToMany("site", site);
        super.enableSoftDelete();
    }
}
