package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.core.model.Festival;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface FestivalRepository extends JpaRepository<Festival, Long> {

    List<Festival> findBySiteIdAndDeletedAtIsNull(Long siteId);
}
