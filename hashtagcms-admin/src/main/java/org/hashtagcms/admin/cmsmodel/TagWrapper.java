package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.model.Tag;

@EloquentModel
public class TagWrapper extends EloquentWrapper<Tag> {

    public TagWrapper() {
        super(Tag.class);
        super.enableSoftDelete();
    }
}
