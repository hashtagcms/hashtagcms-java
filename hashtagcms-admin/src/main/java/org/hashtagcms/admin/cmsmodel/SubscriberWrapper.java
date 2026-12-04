package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.model.Subscriber;

@EloquentModel
public class SubscriberWrapper extends EloquentWrapper<Subscriber> {

    public SubscriberWrapper() {
        super(Subscriber.class);
        super.enableSiteScope();
        super.enableSoftDelete();
    }
}
