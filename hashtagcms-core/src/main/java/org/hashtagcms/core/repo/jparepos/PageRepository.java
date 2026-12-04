package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.core.model.Page;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;

@Repository
public interface PageRepository extends JpaRepository<Page, Long> {

    @Query(value = "SELECT COALESCE(p.read_count, 0) as read_count, p.link_rewrite as link_rewrite " +
            "FROM pages p WHERE p.deleted_at IS NULL " +
            "ORDER BY p.read_count DESC LIMIT :limit", nativeQuery = true)
    List<Map<String, Object>> findTopPagesByReadCount(@Param("limit") int limit);
}
