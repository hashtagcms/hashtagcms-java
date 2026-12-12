package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.support.CacheConstant;
import org.hashtagcms.core.model.ModuleSite;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ModuleSiteRepository extends JpaRepository<ModuleSite, Integer> {


    @Query(value = "select * from module_site ms where ms.site_id = :siteId and ms.platform_id = :platformId "
            + "and ms.category_id = :categoryId and ms.hook_id in :hookIds and ms.deleted_at is null", nativeQuery = true)
    List<ModuleSite> findByModuleSite(@Param("siteId") Long siteId,
                                      @Param("platformId") Long platformId,
                                      @Param("categoryId") Long categoryId,
                                      @Param("hookIds") List<Long> hookIds);


    @Cacheable(cacheNames = CacheConstant.JPA_REPOSITORY_CACHE, keyGenerator = CacheConstant.HASH_CODE_KEY_GENERATOR,  unless = "#result == null")
    @Query(value = "select * from module_site ms where ms.site_id = :siteId and ms.platform_id = :platformId "
            + "and ms.category_id = :categoryId and ms.hook_id in :hookIds and ms.deleted_at is null", nativeQuery = true)
    List<ModuleSite> findByModuleSiteCached(@Param("siteId") Long siteId,
                                      @Param("platformId") Long platformId,
                                      @Param("categoryId") Long categoryId,
                                      @Param("hookIds") List<Long> hookIds);
}
