package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.core.model.Subscriber;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Date;

@Repository
public interface SubscriberRepository extends JpaRepository<Subscriber, Long> {

    long countBySiteIdAndDeletedAtIsNull(Long siteId);

    long countByEmailAndSiteIdAndDeletedAtIsNull(String email, Long siteId);

    @Query("SELECT COUNT(s) FROM Subscriber s WHERE s.siteId = :siteId AND s.createdAt >= :startOfDay AND s.deletedAt IS NULL")
    long countTodayBySiteId(@Param("siteId") Long siteId, @Param("startOfDay") Date startOfDay);
}
