package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.model.City;
import jakarta.persistence.EntityManager;

@EloquentModel
public class CityWrapper extends EloquentWrapper<City> {

    public CityWrapper(CountryLangWrapper countryLang, ZoneWrapper zone) {
        super(City.class);
        super.hasOne("country", countryLang, conf -> {
            conf.foreignKey("country_id");
            conf.localKey("country_id");
        });
        super.hasOne("zone", zone, conf -> {
            conf.foreignKey("id");
            conf.localKey("zone_id");
        });
        super.enableSoftDelete();
    }

}
