package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.model.Gallery;

import org.springframework.beans.factory.annotation.Autowired;

@EloquentModel
public class GalleryWrapper extends EloquentWrapper<Gallery> {

    public GalleryWrapper() {
        super(Gallery.class);
        super.enableSiteScope();
        super.enableSoftDelete();
    }

    @Autowired
    public GalleryWrapper(TagWrapper tag) {
        super(Gallery.class);
        super.enableSiteScope();
        if (tag != null) {
            super.belongsToMany("tag", tag);
        }
        super.enableSoftDelete();
    }
}
