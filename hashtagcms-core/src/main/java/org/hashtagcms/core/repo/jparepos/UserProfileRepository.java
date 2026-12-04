package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.core.model.UserProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserProfileRepository extends JpaRepository<UserProfile, Long> {
    Optional<UserProfile> findByUserIdAndDeletedAtIsNull(Long userId);
    Optional<UserProfile> findByUserId(Long userId);
}
