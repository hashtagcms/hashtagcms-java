package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.model.SiteProp;

@EloquentModel
public class SitePropWrapper extends EloquentWrapper<SiteProp> {

    public SitePropWrapper(PlatformWrapper platform) {
        super(SiteProp.class);
        super.enableSiteScope();
        super.belongsTo("platform", platform);
        super.enableSoftDelete();
    }
}
