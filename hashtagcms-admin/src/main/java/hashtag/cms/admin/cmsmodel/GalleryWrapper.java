package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.model.Gallery;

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
