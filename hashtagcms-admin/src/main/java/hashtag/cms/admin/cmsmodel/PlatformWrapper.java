package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.model.Platform;

@EloquentModel
public class PlatformWrapper extends EloquentWrapper<Platform> {

    public PlatformWrapper(SiteWrapper site) {
        super(Platform.class);
        super.belongsToMany("site", site);
        super.enableSoftDelete();
    }
}
