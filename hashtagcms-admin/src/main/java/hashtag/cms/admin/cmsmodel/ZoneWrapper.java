package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.model.Zone;
import jakarta.persistence.EntityManager;

@EloquentModel
public class ZoneWrapper extends EloquentWrapper<Zone> {

    public ZoneWrapper() {
        super(Zone.class);
    }
}
