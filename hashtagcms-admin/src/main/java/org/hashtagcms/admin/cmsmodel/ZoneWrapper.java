package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.model.Zone;
import jakarta.persistence.EntityManager;

@EloquentModel
public class ZoneWrapper extends EloquentWrapper<Zone> {

    public ZoneWrapper() {
        super(Zone.class);
    }
}
