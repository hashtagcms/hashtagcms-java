package hashtag.cms.core.repo.jparepos;

import hashtag.cms.core.model.Tag;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface TagRepository extends JpaRepository<Tag, Long> {
    Optional<Tag> findByNameAndDeletedAtIsNull(String name);
}
