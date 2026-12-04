package org.hashtagcms.admin.controller;

import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.admin.cmsmodel.SubscriberWrapper;
import org.hashtagcms.core.model.Subscriber;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * Default {@code /subscriber} admin controller.
 * Registered as an overridable default bean in {@code AdminAutoConfiguration}.
 */
@HashtagAdminController
@RequestMapping("/subscriber")
public class SubscriberController extends BaseController<Subscriber, Long> {



    public SubscriberController(SubscriberWrapper subscriberWrapper) {
        super(subscriberWrapper);
    }

    @Override
    protected void configure() {
        dataFields("id", "email", "name", "subscribed_for", "created_at");
        actionFields("delete");
        showAddButton(false);
    }
}
