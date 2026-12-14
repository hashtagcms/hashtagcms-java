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

    /**
     * The modules' properties with their value in one language, as plain (unmanaged) ModuleProp objects whose
     * {@code value} is filled in. A native query could not fill {@code value} (it is not a column), so the frontend
     * fell back to the lazy {@code langs} list outside a session and the page failed.
     */
    String VALUES_FOR_MODULES = "select new org.hashtagcms.core.model.ModuleProp(mp.id, mp.siteId, mp.platformId, mp.moduleId, "
            + "mp.name, mp.group, l.value) "
            + "from ModuleProp mp join mp.langs l "
            + "where l.modulePropLangId.langId = :langId and mp.siteId = :siteId and mp.platformId = :platformId "
            + "and mp.moduleId in :moduleIds";

    @Query(VALUES_FOR_MODULES)
    List<ModuleProp> findAllByModuleIds(@Param("moduleIds") List<Long> moduleIds,
                                        @Param("siteId") long siteId,
                                        @Param("platformId") long platformId,
                                        @Param("langId") long langId);


    @Cacheable(cacheNames = CacheConstant.JPA_REPOSITORY_CACHE, keyGenerator = CacheConstant.HASH_CODE_KEY_GENERATOR,  unless = "#result == null")
    @Query(VALUES_FOR_MODULES)
    List<ModuleProp> findAllByModuleIdsCached(@Param("moduleIds") List<Long> moduleIds,
                                        @Param("siteId") long siteId,
                                        @Param("platformId") long platformId,
                                        @Param("langId") long langId);

    @Query("select new org.hashtagcms.core.model.ModuleProp(mp.id, mp.siteId, mp.platformId, mp.moduleId, mp.name, mp.group, l.value) "
            + "from ModuleProp mp join mp.langs l where l.modulePropLangId.langId = :langId and mp.siteId = :siteId")
    List<ModuleProp> findAllBySiteIdAndLangId(@Param("siteId") long siteId,
                                        @Param("langId") long langId);

}
