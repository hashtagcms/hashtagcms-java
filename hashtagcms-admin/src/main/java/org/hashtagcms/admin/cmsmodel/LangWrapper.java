package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.model.Lang;

@EloquentModel
public class LangWrapper extends EloquentWrapper<Lang> {

    public LangWrapper() {
        super(Lang.class);
        super.enableSoftDelete();
    }
}
