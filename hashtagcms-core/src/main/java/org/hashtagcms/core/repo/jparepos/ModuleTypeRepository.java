package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.core.model.ModuleType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ModuleTypeRepository extends JpaRepository<ModuleType, Long> {

    Optional<ModuleType> findByName(String name);
}
