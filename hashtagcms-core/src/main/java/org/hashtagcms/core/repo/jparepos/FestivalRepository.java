package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.core.model.Festival;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface FestivalRepository extends JpaRepository<Festival, Long> {

    List<Festival> findBySiteIdAndDeletedAtIsNull(Long siteId);

    /**
     * The site's festivals showing on {@code day} (PHP {@code Site::festival()}): published, started on or before
     * the day, ending on or after it, in their sort order.
     */
    @Query("SELECT f FROM Festival f WHERE f.siteId = :siteId AND f.deletedAt IS NULL AND f.publishStatus = 1 "
            + "AND f.startDate <= :day AND f.endDate >= :day ORDER BY f.position ASC")
    List<Festival> findShowing(@Param("siteId") Long siteId, @Param("day") java.util.Date day);
}
