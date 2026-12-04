package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.core.model.Microsite;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface MicrositeRepository extends JpaRepository<Microsite, Long> {
    List<Microsite> findBySiteIdAndDeletedAtIsNull(Long siteId);
    Optional<Microsite> findBySiteIdAndLinkRewriteAndDeletedAtIsNull(Long siteId, String linkRewrite);
}
