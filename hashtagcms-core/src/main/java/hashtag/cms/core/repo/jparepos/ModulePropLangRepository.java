package hashtag.cms.core.repo.jparepos;

import hashtag.cms.core.model.ModulePropLang;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ModulePropLangRepository extends JpaRepository<ModulePropLang, ModulePropLang.ModulePropLangId> {

    List<ModulePropLang> findByModulePropLangIdModulePropId(Long modulePropId);
}
