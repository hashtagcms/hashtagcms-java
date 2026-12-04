package hashtag.cms.core.repo.jparepos;

import hashtag.cms.core.model.LangSite;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface LangSiteRepository extends JpaRepository<LangSite, LangSite.LangSitePk> {
    List<LangSite> findByPkSiteIdAndDeletedAtIsNull(long siteId);
    Optional<LangSite> findByPkLangIdAndPkSiteId(long langId, long siteId);
}
