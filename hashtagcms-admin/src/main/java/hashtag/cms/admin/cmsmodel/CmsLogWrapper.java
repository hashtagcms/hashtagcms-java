package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.model.CmsLog;

@EloquentModel
public class CmsLogWrapper extends EloquentWrapper<CmsLog> {

    public CmsLogWrapper(UserWrapper user, CmsModuleWrapper module) {
        super(CmsLog.class);
        super.enableSiteScope();
        super.belongsTo("user", user);
        super.belongsTo("module", module, conf -> conf.localKey("module_id"));
    }
}
