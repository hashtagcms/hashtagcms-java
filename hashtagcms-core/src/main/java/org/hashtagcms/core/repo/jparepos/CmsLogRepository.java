package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.core.model.CmsLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CmsLogRepository extends JpaRepository<CmsLog, Long> {
}
