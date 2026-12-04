package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.model.ModuleProp;

@EloquentModel
public class ModulePropWrapper extends EloquentWrapper<ModuleProp> {

    public ModulePropWrapper(ModulePropLangWrapper modulePropLang, ModuleWrapper module, PlatformWrapper platform) {
        super(ModuleProp.class);
        super.enableSiteScope();
        super.hasOne("lang", modulePropLang);
        super.belongsTo("module", module);
        super.belongsTo("platform", platform);
        super.enableSoftDelete();
    }
}
