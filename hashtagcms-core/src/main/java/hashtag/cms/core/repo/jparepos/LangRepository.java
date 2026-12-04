package hashtag.cms.core.repo.jparepos;

import hashtag.cms.core.CacheConstant;
import hashtag.cms.core.model.Lang;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface LangRepository extends JpaRepository<Lang, Long> {

    Lang findByIsoCode(String isoCode);


    @Cacheable(cacheNames = CacheConstant.JPA_REPOSITORY_CACHE, keyGenerator = CacheConstant.HASH_CODE_KEY_GENERATOR,  unless = "#result == null")
    @Query(value = "select * from langs where langs.iso_code = :isoCode", nativeQuery = true)
    Lang findByIsoCodeCached(String isoCode);

    List<Lang> findAll();

}
