package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.core.model.CategorySite;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CategorySiteRepository extends JpaRepository<CategorySite, CategorySite.CategorySitePk> {
    List<CategorySite> findByPkSiteIdAndDeletedAtIsNull(long siteId);
    List<CategorySite> findByPkSiteIdAndPkPlatformIdAndDeletedAtIsNull(long siteId, long platformId);
    Optional<CategorySite> findByPkCategoryIdAndPkPlatformIdAndPkSiteId(long categoryId, long platformId, long siteId);
}
