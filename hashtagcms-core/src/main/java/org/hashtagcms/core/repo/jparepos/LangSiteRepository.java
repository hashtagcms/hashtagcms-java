package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.core.model.LangSite;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface LangSiteRepository extends JpaRepository<LangSite, LangSite.LangSitePk> {
    List<LangSite> findByPkSiteIdAndDeletedAtIsNull(long siteId);
    Optional<LangSite> findByPkLangIdAndPkSiteId(long langId, long siteId);
}
