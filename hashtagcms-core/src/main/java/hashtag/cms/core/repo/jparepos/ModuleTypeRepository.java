package hashtag.cms.core.repo.jparepos;

import hashtag.cms.core.model.ModuleType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ModuleTypeRepository extends JpaRepository<ModuleType, Long> {

    Optional<ModuleType> findByName(String name);
}
