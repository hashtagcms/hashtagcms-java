package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.support.CacheConstant;
import org.hashtagcms.core.model.StaticModuleContent;
import org.hashtagcms.core.model.StaticModuleContentLang;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface StaticModuleContentLangRepository extends CrudRepository<StaticModuleContent, StaticModuleContentLang.StaticModuleContentLangPk> {

    @Query(value = "select smcl from StaticModuleContent smc inner join StaticModuleContentLang smcl "
            + "on smc.id = smcl.pk.staticModuleContentId "
            + "and smcl.pk.langId = :langId "
            + "and smc.alias = :alias "
            + "and smc.siteId = :siteId")
    StaticModuleContentLang findBySiteIdModuleAliasAndLang(@Param("siteId") Long siteId,
                                                           @Param("alias") String alias,
                                                           @Param("langId") Long langId);

    @Cacheable(cacheNames = CacheConstant.JPA_REPOSITORY_CACHE, keyGenerator = CacheConstant.HASH_CODE_KEY_GENERATOR,  unless = "#result == null")
    @Query(value = "select smcl from StaticModuleContent smc inner join StaticModuleContentLang smcl "
            + "on smc.id = smcl.pk.staticModuleContentId "
            + "and smcl.pk.langId = :langId "
            + "and smc.alias = :alias "
            + "and smc.siteId = :siteId")
    StaticModuleContentLang findBySiteIdModuleAliasAndLangCached(@Param("siteId") Long siteId,
                                                           @Param("alias") String alias,
                                                           @Param("langId") Long langId);

    @Query(value = "select smc from StaticModuleContent smc inner join StaticModuleContentLang smcl "
            + "on smc.id = smcl.pk.staticModuleContentId "
            + "and smcl.pk.langId = :langId "
            + "and smc.siteId = :siteId")
    List<StaticModuleContent> findAllBySiteIdAndLangId(@Param("siteId") Long siteId,
                                                           @Param("langId") Long langId);
}
