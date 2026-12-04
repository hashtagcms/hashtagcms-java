package org.hashtagcms.core.eloquent;

import org.hashtagcms.core.model.Currency;
import org.hashtagcms.core.model.Site;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BelongsToManyConfigTest {

    static class DummySiteWrapper extends EloquentWrapper<Site> {
        public DummySiteWrapper() {
            super(Site.class);
        }

        public void configureDefaultBelongsToMany(EloquentWrapper<Currency> currencyWrapper) {
            belongsToMany("currencies", currencyWrapper);
        }

        public void configureCustomBelongsToMany(EloquentWrapper<Currency> currencyWrapper) {
            belongsToMany("currencies", currencyWrapper, conf -> {
                conf.pivotTable("site_currencies_custom")
                    .foreignPivotKey("custom_site_id")
                    .relatedPivotKey("custom_currency_id")
                    .withPivot("rate", "is_primary");
            });
        }
    }

    static class DummyCurrencyWrapper extends EloquentWrapper<Currency> {
        public DummyCurrencyWrapper() {
            super(Currency.class);
        }
    }

    @Test
    void testRelationConfigFluentGettersAndSetters() {
        RelationConfig<Currency> config = new RelationConfig<>();
        config.pivotTable("user_roles")
              .foreignPivotKey("user_id")
              .relatedPivotKey("role_id")
              .withPivot("expires_at", "granted_by");

        assertEquals("user_roles", config.pivotTable());
        assertEquals("user_id", config.foreignPivotKey());
        assertEquals("role_id", config.relatedPivotKey());
        assertEquals(List.of("expires_at", "granted_by"), config.withPivot());

        // Test withPivot collection overload
        config.withPivot(List.of("extra_flag"));
        assertEquals(List.of("expires_at", "granted_by", "extra_flag"), config.withPivot());
    }

    @Test
    void testEloquentWrapperBelongsToManyDefaults() {
        DummySiteWrapper siteWrapper = new DummySiteWrapper();
        DummyCurrencyWrapper currencyWrapper = new DummyCurrencyWrapper();

        siteWrapper.configureDefaultBelongsToMany(currencyWrapper);

        RelationConfig<?> config = siteWrapper.relations.get("currencies");
        assertNotNull(config, "Relation currencies should be configured");
        assertEquals(Relation.BELONGS_TO_MANY, config.type);

        // sites (singular: site), currencies (singular: currency)
        // sorted alphabetically: "currency", "site" -> "currency_site"
        assertEquals("currency_site", config.pivotTable());
        assertEquals("site_id", config.foreignPivotKey());
        assertEquals("currency_id", config.relatedPivotKey());
        assertEquals("id", config.localKey());
        assertEquals("id", config.foreignKey());
    }

    @Test
    void testEloquentWrapperBelongsToManyCustomConfiguration() {
        DummySiteWrapper siteWrapper = new DummySiteWrapper();
        DummyCurrencyWrapper currencyWrapper = new DummyCurrencyWrapper();

        siteWrapper.configureCustomBelongsToMany(currencyWrapper);

        RelationConfig<?> config = siteWrapper.relations.get("currencies");
        assertNotNull(config);
        assertEquals("site_currencies_custom", config.pivotTable());
        assertEquals("custom_site_id", config.foreignPivotKey());
        assertEquals("custom_currency_id", config.relatedPivotKey());
        assertEquals(List.of("rate", "is_primary"), config.withPivot());
    }
}
