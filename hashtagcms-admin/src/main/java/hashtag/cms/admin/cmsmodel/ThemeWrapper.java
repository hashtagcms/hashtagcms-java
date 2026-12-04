package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.model.Theme;

@EloquentModel
public class ThemeWrapper extends EloquentWrapper<Theme> {

    public ThemeWrapper(SiteWrapper site) {
        super(Theme.class);
        super.enableSiteScope();
        super.belongsTo("site", site);
        super.enableSoftDelete();
    }
}
