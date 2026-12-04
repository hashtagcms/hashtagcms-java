package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.core.model.CategoryLang;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CategoryLangRepository extends JpaRepository<CategoryLang, CategoryLang.CategoryLangId> {

    List<CategoryLang> findByCategoryLangIdCategoryId(Long categoryId);
}
