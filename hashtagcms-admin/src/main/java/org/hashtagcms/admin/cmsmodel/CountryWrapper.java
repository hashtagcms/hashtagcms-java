package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.eloquent.RelationConfig;
import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.model.Country;
import jakarta.persistence.EntityManager;

@EloquentModel
public class CountryWrapper extends EloquentWrapper<Country> {

    public CountryWrapper(CountryLangWrapper countryLang, CityWrapper city, ZoneWrapper zone,
                          CurrencyWrapper currency, CountrySiteWrapper countrySite, SiteWrapper site) {
        super(Country.class);
        // Defining relations
        super.hasOne("lang", countryLang);
        super.hasMany("langs", countryLang, RelationConfig::disableGlobalScope);
        super.hasMany("city", city);
        super.belongsTo("zone", zone);
        super.belongsTo("currency", currency);
        super.belongsToMany("site", site);
        super.enableSoftDelete();
    }

}