package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.support.CacheConstant;
import org.hashtagcms.core.model.SiteLang;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SiteLangRepository extends JpaRepository<SiteLang, Long> {

    @Query(value = "select s from SiteLang s where s.siteLangId.siteId = :siteId "
            + "and s.siteLangId.langId = :langId")
    SiteLang getSiteLangBySiteIdAndLangId(Long siteId, Long langId);

    @Cacheable(cacheNames = CacheConstant.JPA_REPOSITORY_CACHE, keyGenerator = CacheConstant.HASH_CODE_KEY_GENERATOR,  unless = "#result == null")
    @Query(value = "select s from SiteLang s where s.siteLangId.siteId = :siteId "
            + "and s.siteLangId.langId = :langId")
    SiteLang getSiteLangBySiteIdAndLangIdCached(Long siteId, Long langId);

    @Query(value = "select s from SiteLang s where s.siteLangId.siteId = :siteId and deletedAt is null")
    List<SiteLang> findAllBySiteId(Long siteId);
}
