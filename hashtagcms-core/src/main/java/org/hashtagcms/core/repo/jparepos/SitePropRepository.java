package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.support.CacheConstant;
import org.hashtagcms.core.model.SiteProp;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SitePropRepository extends JpaRepository<SiteProp, Long> {

    @Query(value = "select st from SiteProp st where st .siteId = :siteId and st.platformId = :platformId "
            + "and st.isPublic = :isPublic and st.deletedAt is null")
    List<SiteProp> findBySiteAndPlatformIsPublic(@Param("siteId") Long siteId, @Param("platformId") Long platformId,
                                                 @Param("isPublic") Byte isPublic);


    @Cacheable(cacheNames = CacheConstant.JPA_REPOSITORY_CACHE, keyGenerator = CacheConstant.HASH_CODE_KEY_GENERATOR, unless = "#result == null")
    @Query(value = "select st from SiteProp st where st .siteId = :siteId and st.platformId = :platformId "
            + "and st.isPublic = :isPublic and st.deletedAt is null")
    List<SiteProp> findBySiteAndPlatformIsPublicCached(@Param("siteId") Long siteId, @Param("platformId") Long platformId,
                                                 @Param("isPublic") Byte isPublic);

    @Query(value = "select st from SiteProp st where st .siteId = :siteId and st.deletedAt is null")
    List<SiteProp> findBySiteId(@Param("siteId") Long siteId);
}
