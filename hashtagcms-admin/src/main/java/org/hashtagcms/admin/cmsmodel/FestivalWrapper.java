package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.model.Festival;

@EloquentModel
public class FestivalWrapper extends EloquentWrapper<Festival> {

    public FestivalWrapper() {
        super(Festival.class);
        super.enableSiteScope();
        super.enableSoftDelete();
    }
}
