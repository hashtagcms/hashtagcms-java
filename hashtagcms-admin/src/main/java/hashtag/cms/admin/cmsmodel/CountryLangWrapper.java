package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.eloquent.scope.LangScope;
import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.model.CountryLang;
import jakarta.persistence.EntityManager;

@EloquentModel
public class CountryLangWrapper extends EloquentWrapper<CountryLang> {

    public CountryLangWrapper() {
        super(CountryLang.class);
        super.addGlobalScope("lang", new LangScope<CountryLang>());
    }

}
