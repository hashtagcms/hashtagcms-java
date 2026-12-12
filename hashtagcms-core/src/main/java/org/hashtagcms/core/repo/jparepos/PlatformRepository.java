package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.support.CacheConstant;
import org.hashtagcms.core.model.Platform;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;

@Repository
public interface PlatformRepository extends JpaRepository<Platform, Long> {

    Platform findByLinkRewrite(final String linkRewrite);

    @Cacheable(cacheNames = CacheConstant.JPA_REPOSITORY_CACHE, keyGenerator = CacheConstant.HASH_CODE_KEY_GENERATOR,  unless = "#result == null")
    @Query(value = "select * from platforms where platforms.link_rewrite=:linkRewrite and platforms.deleted_at is null", nativeQuery = true)
    Platform findByLinkRewriteCached(final String linkRewrite);

    @Query(value = "select p.* from platform_site ps left join platforms p "
            + "on ps.platform_id = p.id "
            + "where ps.site_id=:siteId and p.deleted_at IS null", nativeQuery = true)
    List<Platform> findAllBySiteId(final Long siteId);

    @Cacheable(cacheNames = CacheConstant.JPA_REPOSITORY_CACHE, keyGenerator = CacheConstant.HASH_CODE_KEY_GENERATOR,  unless = "#result == null")
    @Query(value = "select p.* from platform_site ps left join platforms p "
            + "on ps.platform_id = p.id "
            + "where ps.site_id=:siteId and p.deleted_at IS null", nativeQuery = true)
    List<Platform> findAllBySiteIdCached(final Long siteId);
}
