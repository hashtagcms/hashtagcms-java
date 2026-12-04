package org.hashtagcms.admin.controller;

import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.admin.cmsmodel.ContactWrapper;
import org.hashtagcms.core.model.Contact;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * Default {@code /contact} admin controller.
 * Registered as an overridable default bean in {@code AdminAutoConfiguration}.
 */
@HashtagAdminController
@RequestMapping("/contact")
public class ContactController extends BaseController<Contact, Long> {



    public ContactController(ContactWrapper contactWrapper) {
        super(contactWrapper);
    }

    @Override
    protected void configure() {
        dataFields("id", "name", "email", "phone", "comment", "created_at");
        actionFields("delete");
        showAddButton(false);
    }
}
