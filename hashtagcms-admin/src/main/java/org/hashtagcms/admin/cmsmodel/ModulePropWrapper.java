package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.model.ModuleProp;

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
