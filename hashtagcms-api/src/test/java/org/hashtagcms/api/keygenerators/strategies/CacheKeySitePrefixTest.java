package org.hashtagcms.api.keygenerators.strategies;

import org.hashtagcms.api.dto.LoadDataRequest;
import org.hashtagcms.api.dto.ModuleLoaderContext;
import org.hashtagcms.core.CacheConstant;
import org.hashtagcms.core.model.Module;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Locks in the {@code site=<site>|} prefix on the site-scoped cache keys, so the
 * cache-management API can evict exactly one site's entries by matching
 * {@code <cacheName>::site=<site>|*}.
 */
class CacheKeySitePrefixTest {

    @Test
    void loadDataKeyStartsWithSiteContextPrefix() {
        LoadDataRequest request = LoadDataRequest.builder()
                .site("acme").platform("web").lang("en").category("home").build();

        String key = new DefaultLoadDataCacheKeyStrategy()
                .generateKey("prod", null, null, request, List.of());

        assertThat(key).startsWith(CacheConstant.sitePrefix("acme")); // "site=acme|"
        assertThat(key).isEqualTo("site=acme|prod_home_web_en_");
    }

    @Test
    void moduleKeyStartsWithSiteIdPrefix() {
        ModuleLoaderContext ctx = ModuleLoaderContext.builder()
                .storeId("s1").langId(1L).siteId(42L).platformId(2L).category("home").build();
        Module module = Module.builder().build();
        module.setId(7L);

        String key = new DefaultModuleCacheKeyStrategy()
                .generateKey("prod", null, null, module, ctx);

        assertThat(key).startsWith(CacheConstant.sitePrefix(42L)); // "site=42|"
        assertThat(key).isEqualTo("site=42|s1_prod_7_1_2_home");
    }

    @Test
    void sitePrefixIsMatchableAndDelimited() {
        // The prefix must be a clean, delimited leading segment (no false partial matches).
        assertThat(CacheConstant.sitePrefix("acme")).isEqualTo("site=acme|");
        assertThat(CacheConstant.sitePrefix(42L)).isEqualTo("site=42|");
    }
}
