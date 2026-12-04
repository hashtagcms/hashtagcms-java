package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.model.Contact;

@EloquentModel
public class ContactWrapper extends EloquentWrapper<Contact> {

    public ContactWrapper() {
        super(Contact.class);
        super.enableSiteScope();
        super.enableSoftDelete();
    }
}
