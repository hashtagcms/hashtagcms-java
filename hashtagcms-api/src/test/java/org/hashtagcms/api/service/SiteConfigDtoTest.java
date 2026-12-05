package org.hashtagcms.api.service;

import org.hashtagcms.api.dto.CountryData;
import org.hashtagcms.api.dto.CurrencyData;
import org.hashtagcms.core.model.Country;
import org.hashtagcms.core.model.CountryLang;
import org.hashtagcms.core.model.Currency;
import org.hashtagcms.core.model.CurrencySite;
import org.hashtagcms.core.model.Zone;
import org.hashtagcms.core.repo.jparepos.CountryLangRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** The site config's zone, currency and country DTOs carry PHP's resource fields, not the JPA entities. */
class SiteConfigDtoTest {

    @Test
    void zoneIsIdAndName() {
        assertThat(SiteConfigService.zoneData(Zone.builder().id(3L).name("Asia").build()))
                .satisfies(z -> {
                    assertThat(z.getId()).isEqualTo(3L);
                    assertThat(z.getName()).isEqualTo("Asia");
                });
    }

    @Test
    void currencyHasTheSitesRateAndMarkup() {
        Currency inr = Currency.builder().id(4L).name("Indian Rupees").isoCode("INR").isoCodeNum("356").sign("₹")
                .blank((byte) 1).format((byte) 1).decimals((byte) 1).conversionRate(0.02173).build();
        CurrencySite cs = CurrencySite.builder().currency(inr).conversionRate(new BigDecimal("0.5")).markup(2).markupType("percent").build();
        CurrencyData d = SiteConfigService.currencyData(cs);
        assertThat(d.getIsoCode()).isEqualTo("INR");
        assertThat(d.getConversionRate()).isEqualTo(0.02173);
        assertThat(d.getConversionRateForSite()).isEqualTo(0.5);
        assertThat(d.getMarkup()).isEqualTo(2);
        assertThat(d.getMarkupType()).isEqualTo("percent");
        assertThat(SiteConfigService.currencyData(null)).isNull();
    }

    @Test
    void countriesAreNamedInTheLanguageWithZoneAndCurrencyIds() {
        CountryLangRepository repo = mock(CountryLangRepository.class);
        CountryLang.CountryLangId key = new CountryLang.CountryLangId();
        key.setCountryId(110L);
        key.setLangId(1L);
        CountryLang india = new CountryLang();
        india.setCountryLangId(key);
        india.setName("India");
        when(repo.findByCountryLangIdLangId(1L)).thenReturn(List.of(india));

        SiteConfigService service = new SiteConfigService();
        ReflectionTestUtils.setField(service, "countryLangRepository", repo);
        Country in = Country.builder().id(110L).isoCode("IN").callPrefix(91).zipCodeFormat("NNN NNN")
                .zone(Zone.builder().id(3L).build()).currency(Currency.builder().id(1L).build()).build();
        Country ax = Country.builder().id(244L).isoCode("AX").build();

        List<CountryData> out = service.countryData(List.of(in, ax), 1L);
        assertThat(out.get(0).getName()).isEqualTo("India");
        assertThat(out.get(0).getZoneId()).isEqualTo(3L);
        assertThat(out.get(0).getCurrencyId()).isEqualTo(1L);
        assertThat(out.get(0).getCallPrefix()).isEqualTo(91);
        assertThat(out.get(1).getName()).isNull();
        assertThat(out.get(1).getZoneId()).isNull();
    }
}
