package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.eloquent.scope.LangScope;
import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.model.CountryLang;
import jakarta.persistence.EntityManager;

@EloquentModel
public class CountryLangWrapper extends EloquentWrapper<CountryLang> {

    public CountryLangWrapper() {
        super(CountryLang.class);
        super.addGlobalScope("lang", new LangScope<CountryLang>());
    }

}
