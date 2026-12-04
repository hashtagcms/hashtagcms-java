package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.model.Tag;

@EloquentModel
public class TagWrapper extends EloquentWrapper<Tag> {

    public TagWrapper() {
        super(Tag.class);
        super.enableSoftDelete();
    }
}
