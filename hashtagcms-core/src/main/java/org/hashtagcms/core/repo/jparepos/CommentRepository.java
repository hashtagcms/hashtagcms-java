package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.core.model.Comment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Date;

@Repository
public interface CommentRepository extends JpaRepository<Comment, Long> {

    long countBySiteIdAndDeletedAtIsNull(Long siteId);

    @Query("SELECT COUNT(c) FROM Comment c WHERE c.siteId = :siteId AND c.createdAt >= :startOfDay AND c.deletedAt IS NULL")
    long countTodayBySiteId(@Param("siteId") Long siteId, @Param("startOfDay") Date startOfDay);
}
