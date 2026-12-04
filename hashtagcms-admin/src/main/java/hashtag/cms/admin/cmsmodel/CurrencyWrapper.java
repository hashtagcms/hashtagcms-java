package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.model.Currency;
import jakarta.persistence.EntityManager;

@EloquentModel
public class CurrencyWrapper extends EloquentWrapper<Currency> {

    public CurrencyWrapper() {
        super(Currency.class);
    }

}
