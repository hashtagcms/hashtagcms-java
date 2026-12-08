package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.support.CacheConstant;
import org.hashtagcms.core.model.Site;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

@Repository
public interface SiteRepository extends JpaRepository<Site, Long> {

    /** Resolve a site by its configured domain (used for host-based frontend routing). */
    Site findByDomain(String domain);

    @Query(value = "select s.* from sites s inner join site_langs sl on sl.site_id=s.id " +
            "where s.context = :context and sl.lang_id=:langId and s.deleted_at is null", nativeQuery = true)
    Site findByContextAndLang(final String context, final long langId);


    @Cacheable(cacheNames = CacheConstant.JPA_REPOSITORY_CACHE, keyGenerator = CacheConstant.HASH_CODE_KEY_GENERATOR,  unless = "#result == null")
    @Query(value = "select s.* from sites s inner join site_langs sl on sl.site_id=s.id " +
            "where s.context = :context and sl.lang_id=:langId and s.deleted_at is null", nativeQuery = true)
    Site findByContextAndLangCached(final String context, final long langId);


    Site findByContext(final String context);


    @Cacheable(cacheNames = CacheConstant.JPA_REPOSITORY_CACHE, keyGenerator = CacheConstant.HASH_CODE_KEY_GENERATOR,  unless = "#result == null")
    @Query(value = "select s.* from sites s where s.context=:context and s.deleted_at is null", nativeQuery = true)
    Site findByContextCached(final String context);

    Optional<Site> findById(final Long id);

    @Query(value = "select s.* from sites s inner join site_user su on su.site_id = s.id where su.user_id = :userId and s.deleted_at is null", nativeQuery = true)
    List<Site> findSitesByUserId(@Param("userId") Long userId);
}
