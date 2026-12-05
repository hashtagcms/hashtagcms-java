package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.support.CacheConstant;
import org.hashtagcms.core.model.CurrencySite;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface CurrencySiteRepository extends JpaRepository<CurrencySite, CurrencySite.CurrencySitePK> {

    CurrencySite findByPkSiteId(long siteId);

    @Cacheable(cacheNames = CacheConstant.JPA_REPOSITORY_CACHE, keyGenerator = CacheConstant.HASH_CODE_KEY_GENERATOR,  unless = "#result == null")
    @Query(value = "select * from currency_site cs where cs.site_id = :siteId", nativeQuery = true)
    CurrencySite findByPkSiteIdCached(long siteId);
}
