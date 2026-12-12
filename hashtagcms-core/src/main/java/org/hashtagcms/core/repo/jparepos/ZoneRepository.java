package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.support.CacheConstant;
import org.hashtagcms.core.model.Zone;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ZoneRepository extends JpaRepository<Zone, Long> {

    List<Zone> findAll();

    @Query(value = "select z.* from zones z inner join site_zone sz "
            + "on z.id = sz.zone_id where sz.site_id=:siteId and z.deleted_at is null", nativeQuery = true)
    List<Zone> findAllBySiteId(long siteId);


    @Cacheable(cacheNames = CacheConstant.JPA_REPOSITORY_CACHE, keyGenerator = CacheConstant.HASH_CODE_KEY_GENERATOR,  unless = "#result == null")
    @Query(value = "select z.* from zones z inner join site_zone sz "
            + "on z.id = sz.zone_id where sz.site_id=:siteId and z.deleted_at is null", nativeQuery = true)
    List<Zone> findAllBySiteIdCached(long siteId);
}
