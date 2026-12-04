package hashtag.cms.core.repo.jparepos;

import hashtag.cms.core.model.CmsLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CmsLogRepository extends JpaRepository<CmsLog, Long> {
}
