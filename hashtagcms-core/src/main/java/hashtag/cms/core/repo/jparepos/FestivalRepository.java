package hashtag.cms.core.repo.jparepos;

import hashtag.cms.core.model.Festival;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface FestivalRepository extends JpaRepository<Festival, Long> {

    List<Festival> findBySiteIdAndDeletedAtIsNull(Long siteId);
}
