package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.support.CacheConstant;
import org.hashtagcms.core.model.Country;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CountryRepository extends JpaRepository<Country, Long> {

    @Query(value = "select c.*, cl.name from countries c "
            + "inner join country_langs cl on c.id = cl.country_id "
            + "inner join country_site cs on c.id=cs.country_id "
            + "where cl.lang_id=:langId and c.deleted_at is null and cs.site_id=:siteId", nativeQuery = true)
    List<Country> findByLangIdAndSiteId(long langId, long siteId);

    @Cacheable(cacheNames = CacheConstant.JPA_REPOSITORY_CACHE, keyGenerator = CacheConstant.HASH_CODE_KEY_GENERATOR,  unless = "#result == null")
    @Query(value = "select c.*, cl.name from countries c "
            + "inner join country_langs cl on c.id = cl.country_id "
            + "inner join country_site cs on c.id=cs.country_id "
            + "where cl.lang_id=:langId and c.deleted_at is null and cs.site_id=:siteId", nativeQuery = true)
    List<Country> findByLangIdAndSiteIdCached(long langId, long siteId);

    // TODO: reduce branching here
    @Query(value = "select c.* from countries c "
            + "inner join country_site cs on c.id=cs.country_id where c.deleted_at is null and cs.site_id=:siteId", nativeQuery = true)
    List<Country> findAllBySiteId(long siteId);

}
