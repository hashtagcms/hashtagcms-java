package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.model.CMSModules;

@EloquentModel
public class CmsModuleWrapper extends EloquentWrapper<CMSModules> {

    public CmsModuleWrapper() {
        super(CMSModules.class);
        super.enableSoftDelete();
    }
}
