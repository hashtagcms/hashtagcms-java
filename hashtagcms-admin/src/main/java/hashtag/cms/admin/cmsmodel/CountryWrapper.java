package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.eloquent.RelationConfig;
import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.model.Country;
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