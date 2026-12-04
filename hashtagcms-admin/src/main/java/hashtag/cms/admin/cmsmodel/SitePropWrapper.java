package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.model.SiteProp;

@EloquentModel
public class SitePropWrapper extends EloquentWrapper<SiteProp> {

    public SitePropWrapper(PlatformWrapper platform) {
        super(SiteProp.class);
        super.enableSiteScope();
        super.belongsTo("platform", platform);
        super.enableSoftDelete();
    }
}
