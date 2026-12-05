package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.support.CacheConstant;
import org.hashtagcms.core.model.ModuleProp;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ModulePropsRepository extends JpaRepository<ModuleProp, Integer> {

    @Query(value = "select mp.*, mpl.value as value "
            + "from module_props mp inner join module_prop_langs mpl on (mp.id=mpl.module_prop_id and mpl.lang_id=:langId) "
            + "where mp.site_id = :siteId and mp.platform_id = :platformId and mp.module_id IN :moduleIds and mp.deleted_at is NULL",
            nativeQuery = true)
    List<ModuleProp> findAllByModuleIds(@Param("moduleIds") List<Long> moduleIds,
                                        @Param("siteId") long siteId,
                                        @Param("platformId") long platformId,
                                        @Param("langId") long langId);


    @Cacheable(cacheNames = CacheConstant.JPA_REPOSITORY_CACHE, keyGenerator = CacheConstant.HASH_CODE_KEY_GENERATOR,  unless = "#result == null")
    @Query(value = "select mp.*, mpl.value as value "
            + "from module_props mp inner join module_prop_langs mpl on (mp.id=mpl.module_prop_id and mpl.lang_id=:langId) "
            + "where mp.site_id = :siteId and mp.platform_id = :platformId and mp.module_id IN :moduleIds and mp.deleted_at is NULL",
            nativeQuery = true)
    List<ModuleProp> findAllByModuleIdsCached(@Param("moduleIds") List<Long> moduleIds,
                                        @Param("siteId") long siteId,
                                        @Param("platformId") long platformId,
                                        @Param("langId") long langId);

    @Query(value = "select mp.*, mpl.value as value "
            + "from module_props mp inner join module_prop_langs mpl on mp.id=mpl.module_prop_id and mpl.lang_id=:langId "
            + "where mp.site_id = :siteId and mp.deleted_at is NULL", nativeQuery = true)
    List<ModuleProp> findAllBySiteIdAndLangId(@Param("siteId") long siteId,
                                        @Param("langId") long langId);

}
