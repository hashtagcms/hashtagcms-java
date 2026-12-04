package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.model.CountrySite;

@EloquentModel
public class CountrySiteWrapper  extends EloquentWrapper<CountrySite>  {

    public CountrySiteWrapper(SiteWrapper siteWrapper) {
        super(CountrySite.class);
        this.belongsTo("site", siteWrapper);
    }
}
