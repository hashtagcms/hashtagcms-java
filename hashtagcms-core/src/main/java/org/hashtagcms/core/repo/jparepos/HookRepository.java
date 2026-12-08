package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.support.CacheConstant;
import org.hashtagcms.core.model.Hook;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface HookRepository extends JpaRepository<Hook, Long> {

    @Query(value = "select * from hooks where hooks.alias IN :aliases and hooks.deleted_at is NULL",
            nativeQuery = true)
    List<Hook> findAllByAliases(@Param("aliases") List<String> aliases);


    @Cacheable(cacheNames = CacheConstant.JPA_REPOSITORY_CACHE, keyGenerator = CacheConstant.HASH_CODE_KEY_GENERATOR,  unless = "#result == null")
    @Query(value = "select * from hooks where hooks.alias IN :aliases and hooks.deleted_at is NULL",
            nativeQuery = true)
    List<Hook> findAllByAliasesCached(@Param("aliases") List<String> aliases);

    @Query(value = "select h.* from hooks h inner join hook_site hs on h.id = hs.hook_id where hs.site_id = :siteId and h.deleted_at is null",
            nativeQuery = true)
    List<Hook> findAllBySiteId(@Param("siteId") Long siteId);
}
