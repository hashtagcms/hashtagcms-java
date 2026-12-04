package hashtag.cms.core.repo.jparepos;

import hashtag.cms.core.model.CategoryLang;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CategoryLangRepository extends JpaRepository<CategoryLang, CategoryLang.CategoryLangId> {

    List<CategoryLang> findByCategoryLangIdCategoryId(Long categoryId);
}
