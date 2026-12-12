package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.support.CacheConstant;
import org.hashtagcms.core.model.Theme;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ThemeRepository extends JpaRepository<Theme, Long> {

    Theme findThemeById(Long id);

    @Cacheable(cacheNames = CacheConstant.JPA_REPOSITORY_CACHE, keyGenerator = CacheConstant.HASH_CODE_KEY_GENERATOR,  unless = "#result == null")
    @Query(value = "select * from themes th where th.id = :id and th.deleted_at is null", nativeQuery = true)
    Theme findThemeByIdCached(Long id);

    @Query(value = "select * from themes th where th.site_id = :siteId and th.deleted_at is null", nativeQuery = true)
    List<Theme> findThemeBySiteId(final Long siteId);
}
