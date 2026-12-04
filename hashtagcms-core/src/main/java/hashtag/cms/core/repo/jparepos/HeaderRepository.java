package hashtag.cms.core.repo.jparepos;

import hashtag.cms.core.model.HeaderContent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface HeaderRepository extends JpaRepository<HeaderContent, Integer> {

    @Query(value = "select modules.id, sites.context, modules.headers "
            + "from sites inner join modules on sites.id=modules.site_id "
            + "where headers IS not null and headers <> ''", nativeQuery = true)
    List<HeaderContent> getCmsHeaders();
}
