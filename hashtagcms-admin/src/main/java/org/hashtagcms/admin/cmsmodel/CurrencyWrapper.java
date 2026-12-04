package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.model.Currency;
import jakarta.persistence.EntityManager;

@EloquentModel
public class CurrencyWrapper extends EloquentWrapper<Currency> {

    public CurrencyWrapper() {
        super(Currency.class);
    }

}
