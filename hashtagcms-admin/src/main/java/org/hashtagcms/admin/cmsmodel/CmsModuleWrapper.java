package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.model.CMSModules;

@EloquentModel
public class CmsModuleWrapper extends EloquentWrapper<CMSModules> {

    public CmsModuleWrapper() {
        super(CMSModules.class);
        super.enableSoftDelete();
    }
}
