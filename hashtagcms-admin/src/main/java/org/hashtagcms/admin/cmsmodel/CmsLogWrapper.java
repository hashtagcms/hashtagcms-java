package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.model.CmsLog;

@EloquentModel
public class CmsLogWrapper extends EloquentWrapper<CmsLog> {

    public CmsLogWrapper(UserWrapper user, CmsModuleWrapper module) {
        super(CmsLog.class);
        super.enableSiteScope();
        super.belongsTo("user", user);
        super.belongsTo("module", module, conf -> conf.localKey("module_id"));
    }
}
