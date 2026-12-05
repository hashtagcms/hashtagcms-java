package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.support.CacheConstant;
import org.hashtagcms.core.model.Module;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ModuleRepository extends JpaRepository<Module, Long> {

    @Query("select m from Module m where m.id IN :ids")
    List<Module> findAllByIds(@Param("ids") List<Long> ids);

    @Cacheable(cacheNames = CacheConstant.JPA_REPOSITORY_CACHE, keyGenerator = CacheConstant.HASH_CODE_KEY_GENERATOR,  unless = "#result == null")
    @Query("select m from Module m where m.id IN :ids")
    List<Module> findAllByIdsCached(@Param("ids") List<Long> ids);


    @Query("select m from Module m where m.alias IN :aliases")
    List<Module> findAllByAliases(@Param("aliases") List<String> aliases);

    @Cacheable(cacheNames = CacheConstant.JPA_REPOSITORY_CACHE, keyGenerator = CacheConstant.HASH_CODE_KEY_GENERATOR,  unless = "#result == null")
    @Query("select m from Module m where m.alias IN :aliases")
    List<Module> findAllByAliasesCached(@Param("aliases") List<String> aliases);

    List<Module> findAllBySiteId(Long siteId);

}
