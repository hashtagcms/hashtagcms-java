package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.model.CountrySite;

@EloquentModel
public class CountrySiteWrapper  extends EloquentWrapper<CountrySite>  {

    public CountrySiteWrapper(SiteWrapper siteWrapper) {
        super(CountrySite.class);
        this.belongsTo("site", siteWrapper);
    }
}
