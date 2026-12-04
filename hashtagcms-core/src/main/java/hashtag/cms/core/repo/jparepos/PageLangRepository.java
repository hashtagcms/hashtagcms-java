package hashtag.cms.core.repo.jparepos;

import hashtag.cms.core.model.PageLang;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PageLangRepository extends JpaRepository<PageLang, PageLang.PageLangId> {

    List<PageLang> findByPageLangIdPageId(Long pageId);
}
