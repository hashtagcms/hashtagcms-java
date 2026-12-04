package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.model.Subscriber;

@EloquentModel
public class SubscriberWrapper extends EloquentWrapper<Subscriber> {

    public SubscriberWrapper() {
        super(Subscriber.class);
        super.enableSiteScope();
        super.enableSoftDelete();
    }
}
