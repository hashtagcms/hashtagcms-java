package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.model.Contact;

@EloquentModel
public class ContactWrapper extends EloquentWrapper<Contact> {

    public ContactWrapper() {
        super(Contact.class);
        super.enableSiteScope();
        super.enableSoftDelete();
    }
}
