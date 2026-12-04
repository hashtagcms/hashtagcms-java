package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.core.model.Tag;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface TagRepository extends JpaRepository<Tag, Long> {
    Optional<Tag> findByNameAndDeletedAtIsNull(String name);
}
